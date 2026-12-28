package main

import (
	"crypto/sha256"
	"crypto/subtle"
	"encoding/json"
	"errors"
	"fmt"
	"html/template"
	"io"
	"log"
	"mime"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"time"
)

const (
	maxCopy     = 50 << 20
	maxQuestion = 400_000
)

type server struct {
	store    *Store
	llm      *LLM
	rates    *Rates
	releases *Releases
	secret   string
}

// NewServer answers only who knows the secret, except for /health.
func NewServer(store *Store, llm *LLM, rates *Rates, releases *Releases, secret string) http.Handler {
	s := &server{store, llm, rates, releases, secret}
	private := http.NewServeMux()
	private.HandleFunc("GET /{$}", s.page)
	private.HandleFunc("GET /about", s.about)
	private.HandleFunc("GET /copy", s.getCopy)
	private.HandleFunc("PUT /copy", s.putCopy)
	private.HandleFunc("GET /older/{name}", s.older)
	private.HandleFunc("POST /read", s.read)
	private.HandleFunc("GET /rate", s.rate)
	private.HandleFunc("GET /app", s.app)
	private.HandleFunc("GET /app.apk", s.apk)

	mux := http.NewServeMux()
	mux.HandleFunc("GET /health", func(w http.ResponseWriter, _ *http.Request) { io.WriteString(w, "ok\n") })
	mux.Handle("/", s.locked(private))
	return logged(mux)
}

func (s *server) locked(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if !s.knows(r) {
			if r.Header.Get("Authorization") != "" {
				// who guesses has to wait
				select {
				case <-time.After(time.Second):
				case <-r.Context().Done():
				}
			}
			w.Header().Set("WWW-Authenticate", `Basic realm="Coffee", charset="UTF-8"`)
			http.Error(w, "Needs the secret", http.StatusUnauthorized)
			return
		}
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("X-Content-Type-Options", "nosniff")
		next.ServeHTTP(w, r)
	})
}

// knows takes the secret as the app sends it, or as a browser's password with any name.
func (s *server) knows(r *http.Request) bool {
	_, said, ok := r.BasicAuth()
	if !ok {
		how, what, _ := strings.Cut(strings.TrimSpace(r.Header.Get("Authorization")), " ")
		if !strings.EqualFold(how, "Bearer") {
			return false
		}
		said = strings.TrimSpace(what)
	}
	// takes as long for a nearly right one as for a wrong one
	a, b := sha256.Sum256([]byte(said)), sha256.Sum256([]byte(s.secret))
	return subtle.ConstantTimeCompare(a[:], b[:]) == 1
}

func (s *server) about(w http.ResponseWriter, _ *http.Request) { s.sendAbout(w, http.StatusOK) }

func (s *server) sendAbout(w http.ResponseWriter, status int) {
	a, err := s.store.About()
	if err != nil {
		fail(w, err)
		return
	}
	if s.llm.Ready() {
		a.Model = s.llm.model
	}
	if rel := s.releases.Now(); rel != nil {
		a.App = rel.Code
	}
	sendJSON(w, status, a)
}

func (s *server) getCopy(w http.ResponseWriter, _ *http.Request) {
	b, err := s.store.Copy()
	sendFile(w, b, err)
}

func (s *server) older(w http.ResponseWriter, r *http.Request) {
	b, err := s.store.OlderCopy(r.PathValue("name"))
	sendFile(w, b, err)
}

func (s *server) putCopy(w http.ResponseWriter, r *http.Request) {
	body, err := io.ReadAll(http.MaxBytesReader(w, r.Body, maxCopy))
	if err != nil {
		http.Error(w, "Too large, or cut off", http.StatusBadRequest)
		return
	}
	basedOn := r.Header.Get("Based-On")
	err = s.store.Put(body, basedOn)
	if a, aboutErr := s.store.About(); aboutErr == nil {
		note(w, "has %d coffees, %d brews, %.8s", a.Coffees, a.Brews, a.Rev)
	}
	switch {
	case err == nil:
		s.sendAbout(w, http.StatusOK)
	case errors.Is(err, errConflict):
		note(w, "phone knew %.8q", basedOn)
		s.sendAbout(w, http.StatusConflict)
	case errors.Is(err, errNotACopy):
		http.Error(w, "That isn't a copy", http.StatusBadRequest)
	default:
		fail(w, err)
	}
}

func (s *server) read(w http.ResponseWriter, r *http.Request) {
	var q Question
	if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, maxQuestion)).Decode(&q); err != nil || !q.valid() {
		http.Error(w, "That isn't a question", http.StatusBadRequest)
		return
	}
	a, said := s.llm.Ask(r.Context(), q)
	note(w, "%s", said)
	sendJSON(w, http.StatusOK, a)
}

func (s *server) rate(w http.ResponseWriter, r *http.Request) {
	q := r.URL.Query()
	rate, err := s.rates.Rate(r.Context(), q.Get("from"), q.Get("to"), q.Get("day"))
	switch {
	case err == nil:
		sendJSON(w, http.StatusOK, map[string]float64{"rate": rate})
	case errors.Is(err, errNoRate):
		http.Error(w, "No such rate", http.StatusNotFound)
	default:
		note(w, "%v", err)
		http.Error(w, "No rates now", http.StatusBadGateway)
	}
}

func (s *server) app(w http.ResponseWriter, r *http.Request) {
	rel := s.releases.Now()
	if rel == nil {
		http.NotFound(w, r)
		return
	}
	sendJSON(w, http.StatusOK, rel)
}

func (s *server) apk(w http.ResponseWriter, r *http.Request) {
	rel := s.releases.Now()
	if rel == nil {
		http.NotFound(w, r)
		return
	}
	f, err := os.Open(rel.path)
	if err != nil {
		fail(w, err)
		return
	}
	defer f.Close()
	note(w, "%s", rel.Name)
	w.Header().Set("Content-Type", "application/vnd.android.package-archive")
	w.Header().Set("Content-Disposition", mime.FormatMediaType("attachment", map[string]string{"filename": filepath.Base(rel.path)}))
	http.ServeContent(w, r, "", time.Time{}, f)
}

var pageTemplate = template.Must(template.New("page").Parse(`<!doctype html>
<html lang=en>
<meta charset=utf-8>
<meta name=viewport content="width=device-width">
<title>Coffee</title>
<style>body{background:#000;color:#f4f3f1;font:17px/1.5 system-ui;max-width:34rem;margin:2rem auto;padding:0 1.2rem}a{color:inherit}li{margin:.3rem 0}</style>
<h1>Coffee</h1>
{{if .About.Rev}}<p>{{.About.Coffees}} coffees, {{.About.Brews}} brews<br>Saved {{.Saved}}
<p><a href=/copy download=coffee.json>Download</a>
{{else}}<p>Nothing here yet. Enter this address in the app: Settings, Server.
{{end}}{{with .App}}<p><a href=/app.apk>App {{.Name}}</a>
{{end}}{{if .Older}}<h2>Earlier</h2>
<ul>{{range .Older}}
<li><a href="/older/{{.Name}}" download>{{.Title}} UTC</a>{{end}}
</ul>
{{end}}</html>
`))

func (s *server) page(w http.ResponseWriter, _ *http.Request) {
	about, err := s.store.About()
	if err != nil {
		fail(w, err)
		return
	}
	names, err := s.store.Older()
	if err != nil {
		fail(w, err)
		return
	}
	type copyLink struct{ Name, Title string }
	var older []copyLink
	for _, n := range names[:min(len(names), 60)] { // 2006-01-02T15-04-05-000.json
		older = append(older, copyLink{n, n[:10] + " " + strings.ReplaceAll(n[11:16], "-", ":")})
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	err = pageTemplate.Execute(w, map[string]any{
		"About": about, "Saved": time.UnixMilli(about.At).Format("2 Jan 2006, 15:04"), "App": s.releases.Now(), "Older": older,
	})
	if err != nil {
		note(w, "%v", err)
	}
}

func sendJSON(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(v) // the phone went away
}

func sendFile(w http.ResponseWriter, b []byte, err error) {
	switch {
	case err != nil:
		fail(w, err)
	case b == nil:
		http.Error(w, "Nothing here", http.StatusNotFound)
	default:
		w.Header().Set("Content-Type", "application/json")
		w.Write(b)
	}
}

func fail(w http.ResponseWriter, err error) {
	note(w, "%v", err)
	http.Error(w, "Something went wrong, see the log", http.StatusInternalServerError)
}

// recorder remembers for the log how a request went.
type recorder struct {
	http.ResponseWriter
	status int
	notes  []string
}

func (r *recorder) WriteHeader(status int) {
	r.status = status
	r.ResponseWriter.WriteHeader(status)
}

func (r *recorder) Unwrap() http.ResponseWriter { return r.ResponseWriter }

func note(w http.ResponseWriter, format string, args ...any) {
	if r, ok := w.(*recorder); ok {
		r.notes = append(r.notes, fmt.Sprintf(format, args...))
	}
}

func logged(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		start := time.Now()
		rec := &recorder{ResponseWriter: w, status: http.StatusOK}
		next.ServeHTTP(rec, r)
		// every phone in use asks this every few seconds
		if (r.URL.Path == "/about" || r.URL.Path == "/health") && rec.status == http.StatusOK {
			return
		}
		host, _, _ := net.SplitHostPort(r.RemoteAddr)
		line := fmt.Sprintf("%s %s %.80q %d %dms", host, r.Method, r.URL.Path, rec.status, time.Since(start).Milliseconds())
		log.Print(strings.Join(append([]string{line}, rec.notes...), ", "))
	})
}
