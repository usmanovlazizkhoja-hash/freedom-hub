package main

import (
	"bufio"
	"encoding/base64"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"net/netip"
	"net/url"
	"strings"
	"testing"
	"time"
)

func start(t *testing.T, change func(*Config)) (*Node, *httptest.Server, string) {
	t.Helper()
	key, line, err := NewKey("anna")
	if err != nil {
		t.Fatal(err)
	}
	users, err := ParseUsers(strings.NewReader("# comment\n\n" + line + "\n"))
	if err != nil {
		t.Fatal(err)
	}
	cfg := Config{Users: users, MaxPerUser: 5, IdleTimeout: 5 * time.Second, AllowPrivate: true}
	if change != nil {
		change(&cfg)
	}
	n := NewNode(cfg)
	s := httptest.NewServer(n)
	t.Cleanup(s.Close)
	return n, s, key
}

func connect(t *testing.T, s *httptest.Server, target, user, key string) (net.Conn, *bufio.Reader, int) {
	t.Helper()
	c, err := net.Dial("tcp", s.Listener.Addr().String())
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { c.Close() })
	c.SetDeadline(time.Now().Add(10 * time.Second))
	req := "CONNECT " + target + " HTTP/1.1\r\nHost: " + target + "\r\n"
	if user != "" {
		req += "Proxy-Authorization: Basic " + base64.StdEncoding.EncodeToString([]byte(user+":"+key)) + "\r\n"
	}
	io.WriteString(c, req+"\r\n")
	br := bufio.NewReader(c)
	resp, err := http.ReadResponse(br, &http.Request{Method: "CONNECT"})
	if err != nil {
		t.Fatal(err)
	}
	return c, br, resp.StatusCode
}

func TestRealHTTPSPageThroughNode(t *testing.T) {
	site := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		io.WriteString(w, strings.Repeat("hello", 100_000))
	}))
	defer site.Close()
	n, s, key := start(t, nil)
	proxy, _ := url.Parse(s.URL)
	proxy.User = url.UserPassword("anna", key)
	client := site.Client()
	client.Transport.(*http.Transport).Proxy = http.ProxyURL(proxy)
	resp, err := client.Get(site.URL)
	if err != nil {
		t.Fatal(err)
	}
	body, _ := io.ReadAll(resp.Body)
	resp.Body.Close()
	if len(body) != 500_000 || n.Tunnels.Load() != 1 || n.Bytes.Load() < 500_000 {
		t.Fatalf("body=%d tunnels=%d bytes=%d", len(body), n.Tunnels.Load(), n.Bytes.Load())
	}
}

func TestStrangersAreRefused(t *testing.T) {
	_, s, key := start(t, nil)
	for _, c := range [][2]string{{"", ""}, {"anna", "wrong"}, {"boris", key}, {"anna", ""}} {
		if _, _, code := connect(t, s, "example.com:443", c[0], c[1]); code != 407 {
			t.Errorf("%v: got %d, want 407", c, code)
		}
	}
}

func TestRepeatedWrongKeysAreBlocked(t *testing.T) {
	_, s, key := start(t, nil)
	for i := 0; i < 20; i++ {
		connect(t, s, "example.com:443", "anna", "wrong")
	}
	if _, _, code := connect(t, s, "example.com:443", "anna", key); code != 429 {
		t.Fatalf("got %d, want 429", code)
	}
}

func TestPrivateDestinationsAreRefused(t *testing.T) {
	_, s, key := start(t, func(c *Config) { c.AllowPrivate = false })
	for _, target := range []string{
		"127.0.0.1:443", "localhost:443", "10.0.0.1:443", "192.168.1.1:80", "169.254.169.254:80",
		"[::1]:443", "[::ffff:127.0.0.1]:443", "0.0.0.0:443", "93.184.216.34:22", "93.184.216.34:25",
	} {
		if _, _, code := connect(t, s, target, "anna", key); code != 403 {
			t.Errorf("%s: got %d, want 403", target, code)
		}
	}
}

func TestIsPublic(t *testing.T) {
	for ip, want := range map[string]bool{
		"8.8.8.8": true, "2606:4700:4700::1111": true, "100.64.0.1": false, "64:ff9b::7f00:1": false,
		"fd00::1": false, "fe80::1": false, "224.0.0.1": false, "255.255.255.255": false, "2002:7f00:1::": false,
	} {
		if got := isPublic(netip.MustParseAddr(ip)); got != want {
			t.Errorf("%s: got %v", ip, got)
		}
	}
}

func TestConnectionLimitAndRelease(t *testing.T) {
	echo, _ := net.Listen("tcp", "127.0.0.1:0")
	defer echo.Close()
	go func() {
		for {
			c, err := echo.Accept()
			if err != nil {
				return
			}
			go func() { io.Copy(c, c); c.Close() }()
		}
	}()
	n, s, key := start(t, func(c *Config) { c.MaxPerUser = 1 })
	c, br, code := connect(t, s, echo.Addr().String(), "anna", key)
	if code != 200 {
		t.Fatal(code)
	}
	io.WriteString(c, "ping\n")
	if got, _ := br.ReadString('\n'); got != "ping\n" {
		t.Fatalf("echo %q", got)
	}
	if _, _, code := connect(t, s, echo.Addr().String(), "anna", key); code != 429 {
		t.Fatalf("second tunnel: %d", code)
	}
	c.Close()
	for i := 0; n.activeTunnels() != 0; i++ {
		if i > 200 {
			t.Fatal("tunnel was not released")
		}
		time.Sleep(10 * time.Millisecond)
	}
}

func TestIdleTunnelCloses(t *testing.T) {
	silent, _ := net.Listen("tcp", "127.0.0.1:0")
	defer silent.Close()
	_, s, key := start(t, func(c *Config) { c.IdleTimeout = 100 * time.Millisecond })
	_, br, code := connect(t, s, silent.Addr().String(), "anna", key)
	if code != 200 {
		t.Fatal(code)
	}
	if _, err := br.ReadByte(); err != io.EOF {
		t.Fatalf("want EOF, got %v", err)
	}
}

func TestOnlyHealthIsServedWithoutTunnel(t *testing.T) {
	_, s, _ := start(t, nil)
	for path, want := range map[string]int{"/healthz": 200, "/": 404} {
		resp, err := http.Get(s.URL + path)
		if err != nil {
			t.Fatal(err)
		}
		resp.Body.Close()
		if resp.StatusCode != want {
			t.Errorf("%s: %d", path, resp.StatusCode)
		}
	}
}

func TestBadUsersFile(t *testing.T) {
	for _, s := range []string{"anna", "anna:zz", ":" + strings.Repeat("0", 64), "anna:00"} {
		if _, err := ParseUsers(strings.NewReader(s)); err == nil {
			t.Errorf("%q accepted", s)
		}
	}
}

func TestProbePageOpensOnlyByItsSecretPath(t *testing.T) {
	var users Users
	_, s, key := start(t, func(c *Config) { users = c.Users })
	get := func(path string) (int, int) {
		resp, err := http.Get(s.URL + path)
		if err != nil {
			t.Fatal(err)
		}
		defer resp.Body.Close()
		body, err := io.ReadAll(resp.Body)
		if err != nil {
			t.Fatal(err)
		}
		return resp.StatusCode, len(body)
	}
	path := probePath(users["anna"])
	// The networks in question freeze at about 16 KB: the page itself must be well below.
	if code, size := get(path); code != 200 || size > 6000 {
		t.Fatal("page", code, size)
	}
	if code, size := get(path + "/data"); code != 200 || size != probeSize {
		t.Fatal("data", code, size)
	}
	for _, wrong := range []string{"/", "/data", "/" + key, path + "0", path + "/other"} {
		if code, _ := get(wrong); code != 404 {
			t.Fatal(wrong, code)
		}
	}
}
