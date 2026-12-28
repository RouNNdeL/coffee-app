package main

import (
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"sync"
	"testing"
	"time"
)

type clock struct{ t time.Time }

func (c *clock) now() time.Time { return c.t }

func testStore(t *testing.T) (*Store, *clock) {
	t.Helper()
	s, err := NewStore(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	c := &clock{time.Date(2026, 12, 26, 10, 0, 0, 0, time.UTC)}
	s.now = c.now
	return s, c
}

func copyOf(coffees int) []byte {
	var ids []string
	for i := range coffees {
		ids = append(ids, fmt.Sprintf(`{"id":%d}`, i+1))
	}
	return fmt.Appendf(nil, `{"format":1,"coffees":[%s],"brews":[]}`, strings.Join(ids, ","))
}

func mustAbout(t *testing.T, s *Store) About {
	t.Helper()
	a, err := s.About()
	if err != nil {
		t.Fatal(err)
	}
	return a
}

func mustOlder(t *testing.T, s *Store) []string {
	t.Helper()
	names, err := s.Older()
	if err != nil {
		t.Fatal(err)
	}
	return names
}

func wantCopy(t *testing.T, s *Store, want []byte) {
	t.Helper()
	if got, err := s.Copy(); err != nil || string(got) != string(want) {
		t.Fatalf("the copy is %s (%v), want %s", got, err, want)
	}
}

func TestOnlyAPhoneThatKnowsTheCopyMayReplaceIt(t *testing.T) {
	s, c := testStore(t)
	if a := mustAbout(t, s); a != (About{}) {
		t.Fatalf("an empty store has %+v", a)
	}
	if err := s.Put(copyOf(1), ""); err != nil {
		t.Fatal(err)
	}
	first := mustAbout(t, s)
	if first.Coffees != 1 || first.At != c.t.UnixMilli() {
		t.Fatalf("got %+v", first)
	}
	for _, basedOn := range []string{"", "abc"} {
		if err := s.Put(copyOf(3), basedOn); !errors.Is(err, errConflict) {
			t.Errorf("based on %q: %v", basedOn, err)
		}
	}
	wantCopy(t, s, copyOf(1))
	if err := s.Put(copyOf(1), ""); err != nil {
		t.Errorf("sent twice, because the answer got lost: %v", err)
	}
	if n := mustOlder(t, s); len(n) != 0 {
		t.Errorf("nothing changed, but there's %v", n)
	}

	c.t = c.t.Add(time.Minute)
	if err := s.Put(copyOf(2), first.Rev); err != nil {
		t.Fatal(err)
	}
	wantCopy(t, s, copyOf(2))
	names := mustOlder(t, s)
	if want := []string{"2026-12-26T10-00-00-000.json"}; !slices.Equal(names, want) {
		t.Fatalf("got %v, want %v", names, want)
	}
	if b, err := s.OlderCopy(names[0]); err != nil || string(b) != string(copyOf(1)) {
		t.Errorf("the earlier copy is %s (%v)", b, err)
	}

	again, err := NewStore(s.dir)
	if err != nil {
		t.Fatal(err)
	}
	wantCopy(t, again, copyOf(2))
}

func TestWhatIsNotACopy(t *testing.T) {
	s, _ := testStore(t)
	if err := s.Put(copyOf(2), ""); err != nil {
		t.Fatal(err)
	}
	for _, b := range []string{"", "{}", "[]", "null", "not json", `{"format":1,"coffees":[]`, `{"format":1,"coffees":[]}`, `{"coffees":[],"brews":[]}`,
		`{"format":1,"coffees":{},"brews":[]}`, `{"format":1,"coffees":[],"brews":[]} {}`, "{\"format\":1,\"coffees\":[\"\xff\"],\"brews\":[]}"} {
		if err := s.Put([]byte(b), mustAbout(t, s).Rev); !errors.Is(err, errNotACopy) {
			t.Errorf("%q: %v", b, err)
		}
	}
	wantCopy(t, s, copyOf(2))
}

func TestTwoPhonesAtTheSameMoment(t *testing.T) {
	s, _ := testStore(t)
	if err := s.Put(copyOf(1), ""); err != nil {
		t.Fatal(err)
	}
	basedOn := mustAbout(t, s).Rev
	const phones = 20
	results := make([]error, phones)
	var wg sync.WaitGroup
	for i := range phones {
		wg.Go(func() { results[i] = s.Put(copyOf(i+2), basedOn) })
	}
	wg.Wait()
	winner := -1
	for i, err := range results {
		switch {
		case err == nil && winner < 0:
			winner = i
		case err == nil:
			t.Errorf("phones %d and %d both replaced the same copy", winner, i)
		case !errors.Is(err, errConflict):
			t.Error(err)
		}
	}
	if winner < 0 {
		t.Fatal("nobody could save")
	}
	wantCopy(t, s, copyOf(winner+2))
}

func TestEarlierCopiesThinOutButNeverDisappear(t *testing.T) {
	s, c := testStore(t)
	for i := range 400 {
		c.t = c.t.Add(12 * time.Hour)
		if err := s.Put(copyOf(i%40+1), mustAbout(t, s).Rev); err != nil {
			t.Fatal(err)
		}
	}
	names := mustOlder(t, s)
	var months []string
	for _, n := range names {
		months = append(months, n[:7])
	}
	want := []string{"2027-07", "2027-06", "2027-05", "2027-04", "2027-03", "2027-02", "2027-01", "2026-12"}
	if got := slices.Compact(months); !slices.Equal(got, want) {
		t.Errorf("months %v, want %v", got, want)
	}
	if len(names) < 40 || len(names) > 60 {
		t.Errorf("%d copies", len(names))
	}
	if names[19][:10] != "2027-07-04" {
		t.Errorf("the last 20 are 10 days, but the 20th is %s", names[19])
	}
}

func TestAFileChangedByHandCounts(t *testing.T) {
	s, _ := testStore(t)
	if err := s.Put(copyOf(1), ""); err != nil {
		t.Fatal(err)
	}
	mustAbout(t, s)
	if err := os.WriteFile(s.file(), copyOf(3), 0o644); err != nil {
		t.Fatal(err)
	}
	if a := mustAbout(t, s); a.Coffees != 3 {
		t.Errorf("got %+v", a)
	}
	if err := os.Remove(s.file()); err != nil {
		t.Fatal(err)
	}
	if a := mustAbout(t, s); a != (About{}) {
		t.Errorf("got %+v", a)
	}
}

func TestAFolderNobodyCanWriteTo(t *testing.T) {
	if os.Getuid() == 0 {
		t.Skip("root can")
	}
	dir := t.TempDir()
	if err := os.Mkdir(filepath.Join(dir, "older"), 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.Chmod(dir, 0o555); err != nil {
		t.Fatal(err)
	}
	defer os.Chmod(dir, 0o755)
	if _, err := NewStore(dir); err == nil {
		t.Error("nobody was told")
	}
}
