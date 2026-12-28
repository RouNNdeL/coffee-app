package main

import (
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"slices"
	"testing"
	"time"
)

func TestRates(t *testing.T) {
	var asked []string
	status, body := 200, `[{"date":"2026-12-24","base":"EUR","quote":"PLN","rate":4.4243}]`
	bank := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		asked = append(asked, r.URL.RawQuery)
		w.WriteHeader(status)
		io.WriteString(w, body)
	}))
	defer bank.Close()
	r := NewRates()
	r.url, r.now = bank.URL, func() time.Time { return time.Date(2026, 12, 27, 9, 0, 0, 0, time.UTC) }
	get := func(from, to, day string) (float64, error) { return r.Rate(t.Context(), from, to, day) }

	for range 2 {
		if rate, err := get("EUR", "PLN", "2026-12-26"); rate != 4.4243 || err != nil {
			t.Fatal(rate, err)
		}
	}
	if want := []string{"base=EUR&date=2026-12-26&providers=ecb&quotes=PLN"}; !slices.Equal(asked, want) {
		t.Errorf("asked %v, want %v", asked, want)
	}
	if rate, err := get("PLN", "PLN", "2026-12-26"); rate != 1 || err != nil {
		t.Error(rate, err)
	}
	for _, c := range [][3]string{{"", "", ""}, {"eur", "PLN", "2026-12-26"}, {"EUR", "PLN&x=1", "2026-12-26"}, {"EUR", "PLN", "soon"}, {"EUR", "PLN", "1999-01-01"}} {
		if _, err := get(c[0], c[1], c[2]); !errors.Is(err, errNoRate) {
			t.Errorf("%v: %v", c, err)
		}
	}
	if len(asked) != 1 {
		t.Errorf("asked for nonsense: %v", asked)
	}
	if _, err := get("EUR", "PLN", "2026-12-28"); err != nil || asked[1] != "base=EUR&date=2026-12-27&providers=ecb&quotes=PLN" {
		t.Errorf("a day to come: %v, asked %v", err, asked)
	}

	body = "[]"
	if _, err := get("CZK", "PLN", "2026-12-26"); !errors.Is(err, errNoRate) {
		t.Errorf("one that isn't there: %v", err)
	}
	status = 404
	if _, err := get("XXX", "PLN", "2026-12-26"); !errors.Is(err, errNoRate) {
		t.Errorf("no such currency: %v", err)
	}
	status = 500
	if _, err := get("GBP", "PLN", "2026-12-26"); err == nil || errors.Is(err, errNoRate) {
		t.Errorf("the bank is closed, that's tried again later: %v", err)
	}
}
