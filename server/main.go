// Command server keeps the household's coffee data and passes copies between the phones.
//
// It also asks a language model on the app's behalf, looks up exchange rates and hands out new versions of the app.
package main

import (
	"cmp"
	"context"
	"errors"
	"fmt"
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
	secretFile := cmp.Or(os.Getenv("SECRET_FILE"), "secret")
	secret, err := readSecret(secretFile)
	if err != nil {
		return err
	}
	dataDir := cmp.Or(os.Getenv("DATA"), "data")
	store, err := NewStore(dataDir)
	if err != nil {
		return err
	}
	llm := NewLLM(cmp.Or(os.Getenv("LLM_URL"), defaultLLM), cmp.Or(os.Getenv("LLM_MODEL"), defaultModel), os.Getenv("LLM_EFFORT"), cmp.Or(os.Getenv("LLM_KEY_FILE"), "llm.key"))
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

// readSecret returns what's in the file, if it's long enough not to be guessed.
func readSecret(path string) (string, error) {
	b, err := os.ReadFile(path)
	if err != nil {
		return "", fmt.Errorf("no secret: %w", err)
	}
	s := strings.TrimSpace(string(b))
	printable := !strings.ContainsFunc(s, func(r rune) bool { return r <= ' ' || r > '~' })
	if len(s) < 16 || !printable {
		return "", fmt.Errorf("the secret in %s has to be alone in that file, at least 16 letters and digits. To make one: openssl rand -hex 16", path)
	}
	return s, nil
}
