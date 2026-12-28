package main

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

// Release is a version of the app the phones can get.
type Release struct {
	Code int      `json:"code"`
	Name string   `json:"name"`
	News []string `json:"news"`
	Size int64    `json:"size"`
	Sha  string   `json:"sha"`

	path string
}

// Releases reads the app's folder, which is part of the image: the APK, the output-metadata.json Gradle wrote beside it,
// and news.txt with what's new, one thing a line.
type Releases struct {
	dir string

	mu    sync.Mutex
	known *Release
	seen  [2]stamp // of the two files known was made from
}

type stamp struct {
	mod  time.Time
	size int64
}

func NewReleases(dir string) *Releases { return &Releases{dir: dir} }

// Now returns nil if there's no app, or it's just being copied.
func (r *Releases) Now() *Release {
	r.mu.Lock()
	defer r.mu.Unlock()
	// every phone in use asks all the time, and the APK is large
	seen := [2]stamp{stampOf(filepath.Join(r.dir, "output-metadata.json")), stampOf(filepath.Join(r.dir, "news.txt"))}
	if seen != r.seen {
		r.known, _ = r.read()
		r.seen = seen
	}
	if r.known == nil || stampOf(r.known.path).size != r.known.Size {
		return nil
	}
	return r.known
}

func (r *Releases) read() (*Release, error) {
	b, err := os.ReadFile(filepath.Join(r.dir, "output-metadata.json"))
	if err != nil {
		return nil, err
	}
	var meta struct {
		Elements []struct {
			VersionCode int    `json:"versionCode"`
			VersionName string `json:"versionName"`
			OutputFile  string `json:"outputFile"`
		} `json:"elements"`
	}
	if err := json.Unmarshal(b, &meta); err != nil {
		return nil, err
	}
	if len(meta.Elements) != 1 {
		return nil, errors.New("not one app")
	}
	e := meta.Elements[0]
	rel := &Release{Code: e.VersionCode, Name: e.VersionName, News: []string{}, path: filepath.Join(r.dir, filepath.Base(e.OutputFile))}
	f, err := os.Open(rel.path)
	if err != nil {
		return nil, err
	}
	defer f.Close()
	sum := sha256.New()
	if rel.Size, err = io.Copy(sum, f); err != nil {
		return nil, err
	}
	rel.Sha = hex.EncodeToString(sum.Sum(nil))
	news, err := os.ReadFile(filepath.Join(r.dir, "news.txt"))
	if err != nil && !errors.Is(err, fs.ErrNotExist) {
		return nil, err
	}
	for line := range strings.Lines(string(news)) {
		if line = strings.TrimSpace(line); line != "" {
			rel.News = append(rel.News, line)
		}
	}
	return rel, nil
}

func stampOf(path string) stamp {
	info, err := os.Stat(path)
	if err != nil {
		return stamp{}
	}
	return stamp{info.ModTime(), info.Size()}
}
