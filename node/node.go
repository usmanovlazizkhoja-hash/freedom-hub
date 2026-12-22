package main

import (
	"context"
	"errors"
	"io"
	"net"
	"net/http"
	"net/netip"
	"sync"
	"sync/atomic"
	"syscall"
	"time"
)

// Config holds everything that can be tuned for one node.
type Config struct {
	Users        Users
	MaxPerUser   int           // simultaneous tunnels for one user
	IdleTimeout  time.Duration // a tunnel without traffic for this long is closed
	AllowPrivate bool          // tests only: lets tunnels reach local addresses

	// Observe is for tests only. It sees each destination and may replace it.
	// A real node never records site names.
	Observe func(addr string) string
}

// Node is an HTTPS CONNECT proxy. It forwards encrypted bytes and never decrypts them.
type Node struct {
	cfg      Config
	dialer   net.Dialer
	failures *failures
	probes   map[string]bool

	mu     sync.Mutex
	active map[string]int

	Tunnels atomic.Int64 // opened since start
	Bytes   atomic.Int64 // forwarded since start, both directions
}

func NewNode(cfg Config) *Node {
	n := &Node{cfg: cfg, failures: newFailures(20, 10*time.Minute), active: map[string]int{}, probes: map[string]bool{}}
	for _, sum := range cfg.Users {
		n.probes[probePath(sum)] = true
	}
	n.dialer.Timeout = 10 * time.Second
	// The check runs on the address that is really dialled, after DNS, so a
	// public name that points to a private address is refused as well.
	n.dialer.Control = func(_, address string, _ syscall.RawConn) error {
		ap, err := netip.ParseAddrPort(address)
		if err != nil {
			return err
		}
		if !cfg.AllowPrivate && !isPublic(ap.Addr()) {
			return errPrivate
		}
		return nil
	}
	return n
}

var errPrivate = errors.New("destination is not a public address")

var reserved = func() []netip.Prefix {
	var out []netip.Prefix
	for _, s := range []string{
		"0.0.0.0/8", "100.64.0.0/10", "192.0.0.0/24", "192.0.2.0/24", "192.88.99.0/24",
		"198.18.0.0/15", "198.51.100.0/24", "203.0.113.0/24", "240.0.0.0/4",
		"64:ff9b::/96", "64:ff9b:1::/48", "100::/64", "2001::/23", "2001:db8::/32", "2002::/16", "fec0::/10",
	} {
		out = append(out, netip.MustParsePrefix(s))
	}
	return out
}()

func isPublic(ip netip.Addr) bool {
	ip = ip.Unmap()
	if !ip.IsGlobalUnicast() || ip.IsPrivate() {
		return false
	}
	for _, p := range reserved {
		if p.Contains(ip) {
			return false
		}
	}
	return true
}

func (n *Node) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodConnect {
		if r.Method == http.MethodGet && r.URL.Host == "" && r.URL.Path == "/healthz" {
			io.WriteString(w, "ok\n")
			return
		}
		if n.probe(w, r) {
			return
		}
		http.Error(w, "not found", http.StatusNotFound)
		return
	}
	ip, _, _ := net.SplitHostPort(r.RemoteAddr)
	if n.failures.blocked(ip) {
		http.Error(w, "too many attempts", http.StatusTooManyRequests)
		return
	}
	header := r.Header.Get("Proxy-Authorization")
	user, ok := n.cfg.Users.Check(header)
	if !ok {
		// A first request without a key is how some clients learn that one is needed.
		if header != "" {
			n.failures.add(ip)
		}
		w.Header().Set("Proxy-Authenticate", `Basic realm="Freedom Hub"`)
		http.Error(w, "key required", http.StatusProxyAuthRequired)
		return
	}
	host, port, err := net.SplitHostPort(r.Host)
	if err != nil || host == "" || !(port == "443" || port == "80" || n.cfg.AllowPrivate) {
		http.Error(w, "destination not allowed", http.StatusForbidden)
		return
	}
	if ip, err := netip.ParseAddr(host); err == nil && !n.cfg.AllowPrivate && !isPublic(ip) {
		http.Error(w, "destination not allowed", http.StatusForbidden)
		return
	}
	if !n.acquire(user) {
		http.Error(w, "too many connections", http.StatusTooManyRequests)
		return
	}
	defer n.release(user)
	n.tunnel(w, r, net.JoinHostPort(host, port))
}

func (n *Node) acquire(user string) bool {
	n.mu.Lock()
	defer n.mu.Unlock()
	if n.active[user] >= n.cfg.MaxPerUser {
		return false
	}
	n.active[user]++
	return true
}

func (n *Node) release(user string) {
	n.mu.Lock()
	defer n.mu.Unlock()
	if n.active[user]--; n.active[user] == 0 {
		delete(n.active, user)
	}
}

func (n *Node) activeTunnels() (total int) {
	n.mu.Lock()
	defer n.mu.Unlock()
	for _, c := range n.active {
		total += c
	}
	return total
}

func (n *Node) tunnel(w http.ResponseWriter, r *http.Request, addr string) {
	if n.cfg.Observe != nil {
		addr = n.cfg.Observe(addr)
	}
	ctx, cancel := context.WithTimeout(r.Context(), 15*time.Second)
	defer cancel()
	remote, err := n.dialer.DialContext(ctx, "tcp", addr)
	if err != nil {
		if errors.Is(err, errPrivate) {
			http.Error(w, "destination not allowed", http.StatusForbidden)
			return
		}
		http.Error(w, "site unreachable", http.StatusBadGateway)
		return
	}
	defer remote.Close()

	client, buffered, err := http.NewResponseController(w).Hijack()
	if err != nil {
		http.Error(w, "unsupported", http.StatusInternalServerError)
		return
	}
	defer client.Close()
	client.SetDeadline(time.Time{})
	if _, err := io.WriteString(client, "HTTP/1.1 200 Connection established\r\n\r\n"); err != nil {
		return
	}
	n.Tunnels.Add(1)

	// Any traffic in either direction keeps both directions open.
	touch := func() {
		t := time.Now().Add(n.cfg.IdleTimeout)
		client.SetReadDeadline(t)
		remote.SetReadDeadline(t)
	}
	touch()
	var wg sync.WaitGroup
	wg.Add(2)
	go func() { defer wg.Done(); n.pipe(remote, buffered, touch) }()
	go func() { defer wg.Done(); n.pipe(client, remote, touch) }()
	wg.Wait()
}

// pipe copies until src ends, then closes only the write side of dst, so that
// the opposite direction can finish.
func (n *Node) pipe(dst net.Conn, src io.Reader, touch func()) {
	buf := make([]byte, 32<<10)
	for {
		k, err := src.Read(buf)
		if k > 0 {
			touch()
			dst.SetWriteDeadline(time.Now().Add(n.cfg.IdleTimeout))
			if _, werr := dst.Write(buf[:k]); werr != nil {
				dst.Close()
				return
			}
			n.Bytes.Add(int64(k))
		}
		if err != nil {
			if cw, ok := dst.(interface{ CloseWrite() error }); ok && errors.Is(err, io.EOF) {
				cw.CloseWrite()
			} else {
				dst.Close()
			}
			return
		}
	}
}
