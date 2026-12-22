package main

import (
	"bufio"
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"encoding/base64"
	"encoding/hex"
	"fmt"
	"io"
	"strings"
	"sync"
	"time"
)

// Users maps a user name to the SHA-256 of that user's key. Keys are random and
// 256 bits long, so a plain hash is enough and the file never holds the key itself.
type Users map[string][sha256.Size]byte

// ParseUsers reads "name:sha256hex" lines. Empty lines and # comments are skipped.
func ParseUsers(r io.Reader) (Users, error) {
	users := Users{}
	sc := bufio.NewScanner(r)
	for n := 1; sc.Scan(); n++ {
		line := strings.TrimSpace(sc.Text())
		if line == "" || strings.HasPrefix(line, "#") {
			continue
		}
		name, sum, ok := strings.Cut(line, ":")
		raw, err := hex.DecodeString(sum)
		if !ok || name == "" || err != nil || len(raw) != sha256.Size {
			return nil, fmt.Errorf("line %d: expected name:sha256", n)
		}
		users[name] = [sha256.Size]byte(raw)
	}
	return users, sc.Err()
}

// NewKey returns a fresh random key and the line to store for it.
func NewKey(name string) (key, line string, err error) {
	if name == "" || strings.ContainsAny(name, ":# \t\n") {
		return "", "", fmt.Errorf("a name must not be empty or contain spaces, ':' or '#'")
	}
	buf := make([]byte, 32)
	if _, err := rand.Read(buf); err != nil {
		return "", "", err
	}
	key = base64.RawURLEncoding.EncodeToString(buf)
	sum := sha256.Sum256([]byte(key))
	return key, name + ":" + hex.EncodeToString(sum[:]), nil
}

// Check validates a Proxy-Authorization header and returns the user name.
func (u Users) Check(header string) (string, bool) {
	scheme, value, ok := strings.Cut(header, " ")
	if !ok || !strings.EqualFold(scheme, "Basic") {
		return "", false
	}
	raw, err := base64.StdEncoding.DecodeString(strings.TrimSpace(value))
	if err != nil {
		return "", false
	}
	name, key, ok := strings.Cut(string(raw), ":")
	if !ok {
		return "", false
	}
	want, known := u[name]
	got := sha256.Sum256([]byte(key))
	same := subtle.ConstantTimeCompare(want[:], got[:]) == 1
	return name, known && same
}

// failures blocks an address after too many wrong keys.
type failures struct {
	mu    sync.Mutex
	limit int
	keep  time.Duration
	seen  map[string]failure
}

type failure struct {
	count int
	until time.Time
}

func newFailures(limit int, keep time.Duration) *failures {
	return &failures{limit: limit, keep: keep, seen: map[string]failure{}}
}

func (f *failures) blocked(ip string) bool {
	f.mu.Lock()
	defer f.mu.Unlock()
	v, ok := f.seen[ip]
	if ok && time.Now().After(v.until) {
		delete(f.seen, ip)
		return false
	}
	return v.count >= f.limit
}

func (f *failures) add(ip string) {
	f.mu.Lock()
	defer f.mu.Unlock()
	now := time.Now()
	if len(f.seen) > 10_000 {
		for k, v := range f.seen {
			if now.After(v.until) {
				delete(f.seen, k)
			}
		}
	}
	v := f.seen[ip]
	if now.After(v.until) {
		v.count = 0
	}
	f.seen[ip] = failure{v.count + 1, now.Add(f.keep)}
}
