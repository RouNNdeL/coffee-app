package main

import (
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"reflect"
	"strings"
	"testing"
	"time"
)

// provider answers with what's next in line, and keeps what it was asked.
type provider struct {
	answers []providerAnswer
	asked   []map[string]any
	paths   []string
	keys    []string
}

type providerAnswer struct {
	status int
	body   string
}

func (p *provider) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	b, _ := io.ReadAll(r.Body)
	var asked map[string]any
	_ = json.Unmarshal(b, &asked)
	p.asked, p.paths, p.keys = append(p.asked, asked), append(p.paths, r.URL.Path), append(p.keys, r.Header.Get("Authorization"))
	a := p.answers[0]
	p.answers = p.answers[1:]
	w.WriteHeader(a.status)
	io.WriteString(w, a.body)
}

func (p *provider) next(status int, body string) {
	p.answers = append(p.answers, providerAnswer{status, body})
}

const fine = `{"choices":[{"finish_reason":"stop","index":0,"message":{"role":"assistant","content":"{\"Name\":1}"}}],"usage":{"prompt_tokens":900,"completion_tokens":50,"total_tokens":1200}}`

var question = Question{System: "Fill in", Input: "Kirinyaga", Schema: json.RawMessage(`{"type":"object"}`)}

func testLLM(t *testing.T) (*LLM, *provider, *clock) {
	t.Helper()
	fake := &provider{}
	srv := httptest.NewServer(fake)
	t.Cleanup(srv.Close)
	key := filepath.Join(t.TempDir(), "llm.key")
	if err := os.WriteFile(key, []byte("the-key\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	c := &clock{time.Now()}
	l := NewLLM(srv.URL+"/v1/", defaultModel, "low", key)
	l.pause, l.now = time.Millisecond, c.now
	return l, fake, c
}

func TestAsksOnceAndPassesTheAnswerOn(t *testing.T) {
	l, fake, _ := testLLM(t)
	fake.next(200, fine)
	a, note := l.Ask(t.Context(), question)
	if a.Text != `{"Name":1}` || a.Trouble != "" {
		t.Errorf("got %+v", a)
	}
	if !strings.Contains(note, "900 in") || !strings.Contains(note, `{"Name":1}`) || strings.Contains(note, "the-key") {
		t.Errorf("the log says %q", note)
	}
	if len(fake.asked) != 1 || fake.keys[0] != "Bearer the-key" || fake.paths[0] != "/v1/chat/completions" {
		t.Fatalf("asked %v with %q", fake.paths, fake.keys)
	}
	want := map[string]any{
		"model":            "gemini-3-flash-preview",
		"reasoning_effort": "low",
		"messages":         []any{map[string]any{"role": "system", "content": "Fill in"}, map[string]any{"role": "user", "content": "Kirinyaga"}},
		"response_format":  map[string]any{"type": "json_schema", "json_schema": map[string]any{"name": "answer", "strict": true, "schema": map[string]any{"type": "object"}}},
	}
	if !reflect.DeepEqual(fake.asked[0], want) {
		t.Errorf("asked %v, want %v", fake.asked[0], want)
	}

	l.effort = ""
	fake.next(200, fine)
	l.Ask(t.Context(), question)
	if _, sent := fake.asked[1]["reasoning_effort"]; sent {
		t.Error("not every model knows about effort")
	}
}

func TestWhatWentWrong(t *testing.T) {
	for _, c := range []struct {
		name, body, want string
		status           int
	}{
		{"the day's limit", `[{"error":{"code":429,"message":"You exceeded your current quota","status":"RESOURCE_EXHAUSTED","details":[{"quotaId":"GenerateRequestsPerDayPerProjectPerModel-FreeTier"}]}}]`, "Daily limit reached, works again tomorrow", 429},
		{"the day's limit, and when", `{"error":{"message":"Rate limit exceeded (limit: 20 requests per day). Please retry in 21h16m16s or upgrade"}}`, "Daily limit reached, works again in 22 h", 429},
		{"too fast, and when", `[{"error":{"code":429,"message":"You exceeded your current quota. Please retry in 38.1s."}}]`, "Try again in 38 s", 429},
		{"too fast", `{"error":{"code":"rate_limit_exceeded","message":"No"}}`, "Try again in a minute", 429},
		{"no money left", `{"error":{"code":"insufficient_quota","message":"No"}}`, failed, 429},
		{"a wrong key", `[{"error":{"code":400,"message":"Please pass a valid API key"}}]`, failed, 400},
		{"no answer in it", `{"choices":[]}`, failed, 200},
		{"an empty answer", `{"choices":[{"finish_reason":"length","message":{"content":null}}]}`, failed, 200},
		{"not json", `<html>`, failed, 200},
		{"not json either", `<html>`, failed, 403},
	} {
		t.Run(c.name, func(t *testing.T) {
			l, fake, _ := testLLM(t)
			fake.next(c.status, c.body)
			if a, note := l.Ask(t.Context(), question); a.Trouble != c.want || a.Text != "" || note == "" {
				t.Errorf("got %+v, the log says %q", a, note)
			}
			if len(fake.asked) != 1 {
				t.Error("asking again would only use it up")
			}
		})
	}
}

func TestTriesAgainWhenTheModelIsBusy(t *testing.T) {
	l, fake, _ := testLLM(t)
	fake.next(503, `{"error":{"code":"service_unavailable"}}`)
	fake.next(200, fine)
	if a, _ := l.Ask(t.Context(), question); a.Text == "" || len(fake.asked) != 2 {
		t.Errorf("got %+v after %d times", a, len(fake.asked))
	}
}

func TestWithoutAKeyNothingIsSent(t *testing.T) {
	l, fake, _ := testLLM(t)
	if err := os.WriteFile(l.keyFile, []byte("\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	if a, _ := l.Ask(t.Context(), question); a.Trouble != failed || len(fake.asked) != 0 || l.Ready() {
		t.Errorf("got %+v", a)
	}
}

func TestTheKeyCannotBeUsedUp(t *testing.T) {
	l, fake, c := testLLM(t)
	for range hourlyLimit {
		fake.next(200, fine)
		if a, _ := l.Ask(t.Context(), question); a.Trouble != "" {
			t.Fatal(a.Trouble)
		}
	}
	if a, _ := l.Ask(t.Context(), question); a.Trouble != "Try again later" {
		t.Errorf("got %+v", a)
	}
	c.t = c.t.Add(time.Hour + time.Second)
	fake.next(200, fine)
	if a, _ := l.Ask(t.Context(), question); a.Trouble != "" {
		t.Error(a.Trouble)
	}
}
