package main

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"regexp"
	"sync"
	"time"
)

var (
	errNoRate = errors.New("no such rate")
	currency  = regexp.MustCompile(`^[A-Z]{3}$`)
)

// Rates knows what a currency was worth on a day, by the European Central Bank.
// Each rate is asked for once. Only the two currencies and the day are sent.
type Rates struct {
	url    string
	client *http.Client
	now    func() time.Time

	mu    sync.Mutex
	known map[string]float64
}

func NewRates() *Rates {
	return &Rates{
		url:    "https://api.frankfurter.dev/v2/rates",
		client: &http.Client{Timeout: 10 * time.Second},
		now:    time.Now,
		known:  map[string]float64{},
	}
}

// Rate returns errNoRate if there is none. A day without one gets the last one before it.
func (r *Rates) Rate(ctx context.Context, from, to, day string) (float64, error) {
	d, err := time.Parse(time.DateOnly, day)
	if err != nil || d.Year() < 2000 || !currency.MatchString(from) || !currency.MatchString(to) {
		return 0, errNoRate
	}
	if from == to {
		return 1, nil
	}
	// the phone's day can already be tomorrow
	day = min(day, r.now().Format(time.DateOnly))
	query := url.Values{"base": {from}, "quotes": {to}, "date": {day}, "providers": {"ecb"}}.Encode()
	r.mu.Lock()
	rate, ok := r.known[query]
	r.mu.Unlock()
	if ok {
		return rate, nil
	}
	if rate, err = r.fetch(ctx, query); err != nil {
		return 0, err
	}
	r.mu.Lock()
	defer r.mu.Unlock()
	if len(r.known) > 2000 {
		clear(r.known)
	}
	r.known[query] = rate
	return rate, nil
}

func (r *Rates) fetch(ctx context.Context, query string) (float64, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, r.url+"?"+query, nil)
	if err != nil {
		return 0, err
	}
	res, err := r.client.Do(req)
	if err != nil {
		return 0, err
	}
	defer res.Body.Close()
	switch res.StatusCode {
	case http.StatusOK:
	case http.StatusBadRequest, http.StatusNotFound, http.StatusUnprocessableEntity:
		return 0, errNoRate
	default:
		return 0, fmt.Errorf("the rates answered %s", res.Status)
	}
	var rates []struct {
		Rate float64 `json:"rate"`
	}
	if err := json.NewDecoder(io.LimitReader(res.Body, 1<<20)).Decode(&rates); err != nil {
		return 0, fmt.Errorf("the rates: %w", err)
	}
	if len(rates) == 0 || rates[0].Rate <= 0 {
		return 0, errNoRate
	}
	return rates[0].Rate, nil
}
