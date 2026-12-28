// Command server keeps the household's coffee data and passes copies between the phones.
//
// It also asks a language model on the app's behalf, looks up exchange rates and hands out new versions of the app.
package main

import (
	"cmp"
	"context"
	"errors"
	"log"
	"net"
	"net/http"
	"os"
	"os/signal"
	"strings"
	"syscall"
	"time"
	_ "time/tzdata" // the image has no time zones of its own
)

func main() {
	if err := run(); err != nil {
		log.Fatal(err)
	}
}

func run() error {
	secret := os.Getenv("SECRET")
	if err := checkSecret(secret); err != nil {
		return err
	}
	dataDir := cmp.Or(os.Getenv("DATA"), "data")
	store, err := NewStore(dataDir)
	if err != nil {
		return err
	}
	llm := NewLLM(cmp.Or(os.Getenv("LLM_URL"), defaultLLM), cmp.Or(os.Getenv("LLM_MODEL"), defaultModel), os.Getenv("LLM_EFFORT"), os.Getenv("LLM_API_KEY"))
	rates := NewRates()
	rates.url = cmp.Or(os.Getenv("RATES_URL"), rates.url)

	srv := &http.Server{
		Handler:           NewServer(store, llm, rates, NewReleases(cmp.Or(os.Getenv("APP"), "app")), secret),
		ReadHeaderTimeout: 10 * time.Second,
		ReadTimeout:       time.Minute,
		IdleTimeout:       2 * time.Minute,
	}
	listener, err := net.Listen("tcp", ":"+cmp.Or(os.Getenv("PORT"), "8420"))
	if err != nil {
		return err
	}
	model := "no key for a model yet"
	if llm.Ready() {
		model = llm.model
	}
	log.Printf("Listening on port %d, data in %s, %s", listener.Addr().(*net.TCPAddr).Port, dataDir, model)

	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	stopped := make(chan error, 1)
	go func() {
		<-ctx.Done()
		grace, cancel := context.WithTimeout(context.Background(), 5*time.Second)
		defer cancel()
		stopped <- srv.Shutdown(grace)
	}()
	if err := srv.Serve(listener); !errors.Is(err, http.ErrServerClosed) {
		return err
	}
	return <-stopped
}

// checkSecret makes sure that it can't be guessed, and that a header can carry it.
func checkSecret(s string) error {
	if len(s) < 16 || strings.ContainsFunc(s, func(r rune) bool { return r <= ' ' || r > '~' }) {
		return errors.New("SECRET has to be at least 16 letters and digits. To make one: openssl rand -hex 16")
	}
	return nil
}
