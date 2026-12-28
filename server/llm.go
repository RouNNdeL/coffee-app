package main

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"regexp"
	"strconv"
	"strings"
	"sync"
	"time"
)

const (
	defaultLLM   = "https://generativelanguage.googleapis.com/v1beta/openai"
	defaultModel = "gemini-3-flash-preview"
	hourlyLimit  = 60
	failed       = "Couldn't read it" // the reason is in the log
)

// Question comes from the app, which knows about coffee. Schema is what the answer has to look like.
type Question struct {
	System string          `json:"system"`
	Input  string          `json:"input"`
	Schema json.RawMessage `json:"schema"`
}

func (q Question) valid() bool {
	return q.System != "" && q.Input != "" && bytes.HasPrefix(bytes.TrimSpace(q.Schema), []byte("{"))
}

// Answer has the model's text for the app to check, or in Trouble why there's none.
type Answer struct {
	Text    string `json:"text"`
	Trouble string `json:"trouble"`
}

// LLM passes questions on to any provider with an OpenAI-compatible chat completions API.
// The key never leaves the server except to that provider.
type LLM struct {
	url     string // without /chat/completions
	model   string
	effort  string // reasoning_effort, not sent if empty
	keyFile string
	client  *http.Client
	pause   time.Duration
	now     func() time.Time

	mu    sync.Mutex
	asked []time.Time // in the last hour
}

func NewLLM(url, model, effort, keyFile string) *LLM {
	return &LLM{
		url:     strings.TrimSuffix(url, "/"),
		model:   model,
		effort:  effort,
		keyFile: keyFile,
		client:  &http.Client{Timeout: 40 * time.Second},
		pause:   2 * time.Second,
		now:     time.Now,
	}
}

// key is read each time, so a new one works without a restart.
func (l *LLM) key() string {
	b, _ := os.ReadFile(l.keyFile)
	return strings.TrimSpace(string(b))
}

func (l *LLM) Ready() bool { return l.key() != "" }

// Ask returns the answer, and a note for the log.
func (l *LLM) Ask(ctx context.Context, q Question) (Answer, string) {
	key := l.key()
	if key == "" {
		return Answer{Trouble: failed}, "no key"
	}
	if !l.allowed() {
		return Answer{Trouble: "Try again later"}, fmt.Sprintf("over %d an hour", hourlyLimit)
	}
	status, body, err := l.send(ctx, key, q)
	if err == nil && status >= 500 {
		select {
		case <-time.After(l.pause):
		case <-ctx.Done():
		}
		status, body, err = l.send(ctx, key, q)
	}
	if err != nil {
		return Answer{Trouble: failed}, err.Error()
	}
	if status != http.StatusOK {
		return refused(status, body)
	}
	return understood(body)
}

// allowed counts, so that nobody on the network can use the key up.
func (l *LLM) allowed() bool {
	l.mu.Lock()
	defer l.mu.Unlock()
	now := l.now()
	for len(l.asked) > 0 && now.Sub(l.asked[0]) > time.Hour {
		l.asked = l.asked[1:]
	}
	if len(l.asked) >= hourlyLimit {
		return false
	}
	l.asked = append(l.asked, now)
	return true
}

type message struct {
	Role    string `json:"role"`
	Content string `json:"content"`
}

func (l *LLM) send(ctx context.Context, key string, q Question) (int, []byte, error) {
	ask := map[string]any{
		"model":    l.model,
		"messages": []message{{"system", q.System}, {"user", q.Input}},
		"response_format": map[string]any{
			"type":        "json_schema",
			"json_schema": map[string]any{"name": "answer", "strict": true, "schema": q.Schema},
		},
	}
	if l.effort != "" {
		ask["reasoning_effort"] = l.effort
	}
	body, err := json.Marshal(ask)
	if err != nil {
		return 0, nil, err
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, l.url+"/chat/completions", bytes.NewReader(body))
	if err != nil {
		return 0, nil, err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Authorization", "Bearer "+key)
	res, err := l.client.Do(req)
	if err != nil {
		return 0, nil, err
	}
	defer res.Body.Close()
	b, err := io.ReadAll(io.LimitReader(res.Body, 4<<20))
	return res.StatusCode, b, err
}

func understood(body []byte) (Answer, string) {
	var r struct {
		Choices []struct {
			FinishReason string  `json:"finish_reason"`
			Message      message `json:"message"`
		} `json:"choices"`
		Usage struct {
			Prompt     int `json:"prompt_tokens"`
			Completion int `json:"completion_tokens"`
			Total      int `json:"total_tokens"`
		} `json:"usage"`
	}
	if err := json.Unmarshal(body, &r); err != nil {
		return Answer{Trouble: failed}, err.Error()
	}
	if len(r.Choices) == 0 || r.Choices[0].Message.Content == "" {
		return Answer{Trouble: failed}, "no answer in it: " + short(string(body), 300)
	}
	c := r.Choices[0]
	return Answer{Text: c.Message.Content}, fmt.Sprintf("tokens %d in, %d out, %d in all, %s: %s", r.Usage.Prompt, r.Usage.Completion, r.Usage.Total, c.FinishReason, short(c.Message.Content, 4000))
}

var (
	perDay       = regexp.MustCompile(`(?i)per ?day`)
	retryHours   = regexp.MustCompile(`retry in (\d+)h`)
	retrySeconds = regexp.MustCompile(`retry in (\d+)(?:\.\d+)?s`)
)

// refused says when it's worth trying again. Providers don't agree on what an error looks like, but they all say it in words.
func refused(status int, body []byte) (Answer, string) {
	said := string(body)
	trouble := failed
	if status == http.StatusTooManyRequests && !strings.Contains(said, "insufficient_quota") {
		if m := retryHours.FindStringSubmatch(said); m != nil {
			hours, _ := strconv.Atoi(m[1])
			trouble = fmt.Sprintf("Daily limit reached, works again in %d h", hours+1)
		} else if perDay.MatchString(said) {
			trouble = "Daily limit reached, works again tomorrow"
		} else if m := retrySeconds.FindStringSubmatch(said); m != nil {
			trouble = fmt.Sprintf("Try again in %s s", m[1])
		} else {
			trouble = "Try again in a minute"
		}
	}
	return Answer{Trouble: trouble}, fmt.Sprintf("the model's provider answered %d: %s", status, short(said, 300))
}

// short puts a text on one line of the log.
func short(s string, most int) string {
	s = strings.Join(strings.Fields(s), " ")
	if len(s) > most {
		s = strings.ToValidUTF8(s[:most], "") + "…"
	}
	return s
}
