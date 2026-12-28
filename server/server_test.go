package main

import (
	"bytes"
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"testing"
	"time"
)

const testSecret = "correct-horse-battery"

type testServer struct {
	t      *testing.T
	url    string
	store  *Store
	clock  *clock
	llm    *provider
	appDir string
}

func startServer(t *testing.T) *testServer {
	t.Helper()
	store, c := testStore(t)
	llm, fake, _ := testLLM(t)
	dir := t.TempDir()
	srv := httptest.NewServer(NewServer(store, llm, NewRates(), NewReleases(dir), testSecret))
	t.Cleanup(srv.Close)
	return &testServer{t, srv.URL, store, c, fake, dir}
}

type response struct {
	status int
	body   string
	header http.Header
}

func (s *testServer) send(method, path, body string, headers ...string) response {
	s.t.Helper()
	req, err := http.NewRequest(method, s.url+path, strings.NewReader(body))
	if err != nil {
		s.t.Fatal(err)
	}
	for i := 0; i < len(headers); i += 2 {
		req.Header.Set(headers[i], headers[i+1])
	}
	res, err := http.DefaultClient.Do(req)
	if err != nil {
		s.t.Fatal(err)
	}
	defer res.Body.Close()
	b, err := io.ReadAll(res.Body)
	if err != nil {
		s.t.Fatal(err)
	}
	return response{res.StatusCode, string(b), res.Header}
}

func (s *testServer) phone(method, path, body string, headers ...string) response {
	s.t.Helper()
	return s.send(method, path, body, append(headers, "Authorization", "Bearer "+testSecret)...)
}

func parse[T any](t *testing.T, r response) T {
	t.Helper()
	var v T
	if err := json.Unmarshal([]byte(r.body), &v); err != nil {
		t.Fatalf("%v in %s", err, r.body)
	}
	return v
}

func TestCopiesOverTheNetwork(t *testing.T) {
	s := startServer(t)
	if r := s.phone("GET", "/copy", ""); r.status != 404 {
		t.Errorf("an empty server answers %d", r.status)
	}
	if r := s.phone("GET", "/", ""); !strings.Contains(r.body, "Nothing here yet") {
		t.Error(r.body)
	}
	r := s.phone("PUT", "/copy", string(copyOf(2)))
	about := parse[About](t, r)
	if r.status != 200 || about.Coffees != 2 || about.Rev != rev(copyOf(2)) || about.Model != defaultModel {
		t.Fatalf("%d %+v", r.status, about)
	}
	if got := parse[About](t, s.phone("GET", "/about", "")); got != about {
		t.Errorf("got %+v, want %+v", got, about)
	}
	if r := s.phone("PUT", "/copy", string(copyOf(5)), "Based-On", "x"); r.status != 409 || parse[About](t, r) != about {
		t.Errorf("a phone that's behind: %+v", r)
	}
	if r := s.phone("PUT", "/copy", "hello", "Based-On", about.Rev); r.status != 400 {
		t.Errorf("not a copy: %d", r.status)
	}
	s.clock.t = s.clock.t.Add(time.Minute)
	if r := s.phone("PUT", "/copy", string(copyOf(3)), "Based-On", about.Rev); r.status != 200 {
		t.Errorf("got %+v", r)
	}
	if r := s.phone("GET", "/copy", ""); r.body != string(copyOf(3)) || r.header.Get("Cache-Control") != "no-store" {
		t.Errorf("got %+v", r)
	}
	name := mustOlder(t, s.store)[0]
	if r := s.phone("GET", "/older/"+name, ""); r.body != string(copyOf(2)) {
		t.Errorf("got %+v", r)
	}
	if page := s.phone("GET", "/", "").body; !strings.Contains(page, "3 coffees, 0 brews") || !strings.Contains(page, `<a href="/older/`+name+`" download>2026-12-26 10:00 UTC</a>`) {
		t.Error(page)
	}
	for _, path := range []string{"/older/..%2Fcopy.json", "/older/", "/older/none.json", "/nothing", "/app", "/app.apk"} {
		if r := s.phone("GET", path, ""); r.status != 404 {
			t.Errorf("%s: %d", path, r.status)
		}
	}
	if r := s.phone("DELETE", "/copy", ""); r.status != 405 {
		t.Errorf("deleting: %d", r.status)
	}
}

func TestNothingWithoutTheSecret(t *testing.T) {
	s := startServer(t)
	if err := s.store.Put(copyOf(2), ""); err != nil {
		t.Fatal(err)
	}
	for _, path := range []string{"/", "/about", "/copy", "/older/x", "/rate?from=EUR&to=PLN&day=2026-12-01", "/app", "/app.apk", "/nothing", "//copy", "/health/../copy"} {
		r := s.send("GET", path, "")
		if r.status != 401 || strings.Contains(r.body, "coffees") || !strings.HasPrefix(r.header.Get("WWW-Authenticate"), "Basic") {
			t.Errorf("%s: %+v", path, r)
		}
	}
	if r := s.send("PUT", "/copy", string(copyOf(9))); r.status != 401 {
		t.Errorf("got %d", r.status)
	}
	wantCopy(t, s.store, copyOf(2))
	if r := s.send("GET", "/health", ""); r.status != 200 || r.body != "ok\n" {
		t.Errorf("health: %+v", r)
	}

	basic := func(password string) string {
		r, _ := http.NewRequest("GET", "/", nil)
		r.SetBasicAuth("anyone", password)
		return r.Header.Get("Authorization")
	}
	for _, right := range []string{"Bearer " + testSecret, "bearer " + testSecret, basic(testSecret)} {
		if r := s.send("GET", "/", "", "Authorization", right); !strings.Contains(r.body, "2 coffees") {
			t.Errorf("%s: %+v", right, r)
		}
	}
	for _, wrong := range []string{"Bearer", "Bearer ", "Bearer correct-horse-batter", "Bearer " + testSecret + "x", "Bearer " + strings.ToUpper(testSecret), testSecret, "Basic " + testSecret, "Basic !!", basic(""), basic("nope")} {
		t.Run(wrong, func(t *testing.T) {
			t.Parallel() // each has to wait
			start := time.Now()
			if r := s.send("GET", "/about", "", "Authorization", wrong); r.status != 401 {
				t.Errorf("got %+v", r)
			}
			if time.Since(start) < time.Second {
				t.Error("who guesses has to wait")
			}
		})
	}
}

func TestReadSecret(t *testing.T) {
	file := filepath.Join(t.TempDir(), "secret")
	for content, ok := range map[string]bool{"0123456789abcdef\n": true, "": false, "short": false, "0123456789 abcdef": false, "żółć0123456789abcdef": false} {
		if err := os.WriteFile(file, []byte(content), 0o600); err != nil {
			t.Fatal(err)
		}
		if s, err := readSecret(file); (err == nil) != ok || ok && s != strings.TrimSpace(content) {
			t.Errorf("%q: %q, %v", content, s, err)
		}
	}
	if _, err := readSecret(file + "x"); err == nil {
		t.Error("there's no such file")
	}
}

func TestQuestionsOverTheNetwork(t *testing.T) {
	s := startServer(t)
	s.llm.next(200, fine)
	ask, _ := json.Marshal(question)
	if r := s.phone("POST", "/read", string(ask)); r.status != 200 || parse[Answer](t, r) != (Answer{Text: `{"Name":1}`}) {
		t.Errorf("got %+v", r)
	}
	for _, body := range []string{"", "{}", "hello", `{"system":"a","input":"b"}`, `{"system":"a","input":"b","schema":"c"}`, `{"system":"` + strings.Repeat("x", maxQuestion) + `"}`} {
		if r := s.phone("POST", "/read", body); r.status != 400 {
			t.Errorf("%.40s: %+v", body, r)
		}
	}
	if len(s.llm.asked) != 1 {
		t.Errorf("the model was asked %d times", len(s.llm.asked))
	}
}

func TestTheAppForThePhones(t *testing.T) {
	s := startServer(t)
	put := func(name string, b []byte) {
		t.Helper()
		if err := os.WriteFile(filepath.Join(s.appDir, name), b, 0o644); err != nil {
			t.Fatal(err)
		}
	}
	offered := func() int { return parse[About](t, s.phone("GET", "/about", "")).App }
	if offered() != 0 {
		t.Error("there's no app yet")
	}

	apk := bytes.Repeat([]byte("coffee"), 50_000)
	put("news.txt", []byte("A wheel\n\n Updates \n"))
	put("c-58.apk", apk)
	put("output-metadata.json", []byte(`{"elements":[{"versionCode":58,"versionName":"0.58.0","outputFile":"../c-58.apk"}]}`))
	if offered() != 58 {
		t.Error("the app isn't offered")
	}
	rel := parse[Release](t, s.phone("GET", "/app", ""))
	if rel.Code != 58 || rel.Name != "0.58.0" || !slices.Equal(rel.News, []string{"A wheel", "Updates"}) || rel.Size != 300_000 || rel.Sha != rev(apk) {
		t.Errorf("got %+v", rel)
	}
	r := s.phone("GET", "/app.apk", "")
	if r.body != string(apk) || r.header.Get("Content-Length") != "300000" || r.header.Get("Content-Type") != "application/vnd.android.package-archive" || !strings.Contains(r.header.Get("Content-Disposition"), "c-58.apk") {
		t.Errorf("%d, %v", len(r.body), r.header)
	}
	if page := s.phone("GET", "/", "").body; !strings.Contains(page, "App 0.58.0") {
		t.Error(page)
	}

	put("c-58.apk", apk[:1000])
	if offered() != 0 {
		t.Error("half copied")
	}
	put("output-metadata.json", []byte("{"))
	if offered() != 0 {
		t.Error("half written")
	}
}
