package main

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io/fs"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"sync"
	"time"
	"unicode/utf8"
)

var (
	errNotACopy = errors.New("not a copy")
	errConflict = errors.New("the phone doesn't know the newest copy")
)

// About says what the server has. Rev names the copy by its content and is empty when there's none.
type About struct {
	Rev     string `json:"rev"`
	At      int64  `json:"at"` // milliseconds since 1970
	Coffees int    `json:"coffees"`
	Brews   int    `json:"brews"`
	Model   string `json:"model"` // reads pages and bags, empty without a key
	App     int    `json:"app"`   // version code of the app for the phones, 0 for none
}

// Store keeps the newest copy in copy.json and the earlier ones by date in older/.
//
// The phones put their changes together themselves. The store only makes sure that a copy
// is replaced by a phone that knows it, so nothing is overwritten unseen.
type Store struct {
	dir string
	now func() time.Time

	mu    sync.Mutex
	known About // of the file with this time and size
	mod   time.Time
	size  int64
}

func NewStore(dir string) (*Store, error) {
	if err := os.MkdirAll(filepath.Join(dir, "older"), 0o755); err != nil {
		return nil, err
	}
	// better to find out now than when a phone wants to save
	f, err := os.CreateTemp(dir, ".writable")
	if err != nil {
		return nil, err
	}
	f.Close()
	return &Store{dir: dir, now: time.Now}, os.Remove(f.Name())
}

func (s *Store) file() string { return filepath.Join(s.dir, "copy.json") }

// Copy returns the newest copy, nil if there's none.
func (s *Store) Copy() ([]byte, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.read()
}

func (s *Store) read() ([]byte, error) {
	b, err := os.ReadFile(s.file())
	if errors.Is(err, fs.ErrNotExist) {
		return nil, nil
	}
	return b, err
}

// About is asked for every few seconds by every phone in use, so it's only worked out when the file changed.
func (s *Store) About() (About, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	info, err := os.Stat(s.file())
	if errors.Is(err, fs.ErrNotExist) {
		return About{}, nil
	}
	if err != nil {
		return About{}, err
	}
	if s.known.Rev != "" && info.ModTime().Equal(s.mod) && info.Size() == s.size {
		return s.known, nil
	}
	b, err := s.read()
	if err != nil {
		return About{}, err
	}
	about, err := describe(b)
	if err != nil {
		return About{}, fmt.Errorf("%s: %w", s.file(), err)
	}
	about.At = info.ModTime().UnixMilli()
	s.known, s.mod, s.size = about, info.ModTime(), info.Size()
	return about, nil
}

// Put replaces the copy. basedOn is the revision the phone started from; errConflict if that isn't the newest.
func (s *Store) Put(body []byte, basedOn string) error {
	if _, err := describe(body); err != nil {
		return err
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	old, err := s.read()
	if err != nil {
		return err
	}
	if old != nil {
		switch rev(old) {
		case rev(body):
			return nil // sent twice, because the answer got lost
		case basedOn:
		default:
			return errConflict
		}
		if err := s.keep(old); err != nil {
			return err
		}
	}
	if err := write(s.file(), body); err != nil {
		return err
	}
	s.known = About{}
	now := s.now()
	return os.Chtimes(s.file(), now, now)
}

// keep puts a copy that's being replaced into older/, then thins that out.
func (s *Store) keep(old []byte) error {
	info, err := os.Stat(s.file())
	if err != nil {
		return err
	}
	at := info.ModTime().UTC()
	name := fmt.Sprintf("%s-%03d.json", at.Format("2006-01-02T15-04-05"), at.Nanosecond()/int(time.Millisecond))
	if err := write(filepath.Join(s.dir, "older", name), old); err != nil {
		return err
	}
	return s.thinOut()
}

// thinOut leaves the last 20, then one a day for a month, then one a month for good.
func (s *Store) thinOut() error {
	names, err := s.Older()
	if err != nil {
		return err
	}
	monthAgo := s.now().UTC().AddDate(0, 0, -31).Format(time.DateOnly)
	days, months := map[string]bool{}, map[string]bool{}
	for i, name := range names { // newest first
		day, month := name[:10], name[:7]
		stays := i < 20 || day >= monthAgo && !days[day] || !months[month]
		days[day], months[month] = true, true
		if !stays {
			if err := os.Remove(filepath.Join(s.dir, "older", name)); err != nil {
				return err
			}
		}
	}
	return nil
}

// Older returns the names of the earlier copies, the newest first.
func (s *Store) Older() ([]string, error) {
	entries, err := os.ReadDir(filepath.Join(s.dir, "older"))
	if err != nil {
		return nil, err
	}
	var names []string
	for _, e := range entries {
		if n := e.Name(); !strings.HasPrefix(n, ".") && strings.HasSuffix(n, ".json") && len(n) >= len("2006-01-02T15-04.json") {
			names = append(names, n)
		}
	}
	slices.Sort(names)
	slices.Reverse(names)
	return names, nil
}

// OlderCopy returns nil if there's none with that name.
func (s *Store) OlderCopy(name string) ([]byte, error) {
	names, err := s.Older()
	if err != nil || !slices.Contains(names, name) {
		return nil, err
	}
	return os.ReadFile(filepath.Join(s.dir, "older", name))
}

// write replaces a file whole or not at all, also when the power goes.
func write(path string, b []byte) error {
	tmp := filepath.Join(filepath.Dir(path), "."+filepath.Base(path)+".new")
	f, err := os.Create(tmp)
	if err != nil {
		return err
	}
	_, err = f.Write(b)
	if err == nil {
		err = f.Sync()
	}
	if err := errors.Join(err, f.Close()); err != nil {
		return err
	}
	return os.Rename(tmp, path)
}

// rev has to be the same as About.rev in the app.
func rev(b []byte) string {
	sum := sha256.Sum256(b)
	return hex.EncodeToString(sum[:])
}

// describe looks only at what the server has to know. The rest is the app's business.
func describe(b []byte) (About, error) {
	var c struct {
		Format  *int               `json:"format"`
		Coffees *[]json.RawMessage `json:"coffees"`
		Brews   *[]json.RawMessage `json:"brews"`
	}
	if !utf8.Valid(b) || json.Unmarshal(b, &c) != nil || c.Format == nil || c.Coffees == nil || c.Brews == nil {
		return About{}, errNotACopy
	}
	return About{Rev: rev(b), Coffees: len(*c.Coffees), Brews: len(*c.Brews)}, nil
}
