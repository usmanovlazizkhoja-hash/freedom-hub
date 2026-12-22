package main

import (
	"context"
	"crypto"
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/rand"
	"crypto/tls"
	"crypto/x509"
	"encoding/pem"
	"errors"
	"fmt"
	"io"
	"log"
	"net"
	"net/http"
	"net/netip"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"sync"
	"time"

	"golang.org/x/crypto/acme"
)

// Certs gets and renews a certificate for the bare IP address of this server, so that a node
// needs no domain name. Let's Encrypt issues such certificates for about six days and proves the
// address by opening a TLS connection to port 443, which the node itself answers.
type Certs struct {
	Directory string                                // ACME directory URL
	State     string                                // folder for the account key and the certificate
	Address   func(context.Context) (string, error) // public address of this server
	Client    *http.Client                          // nil for the usual one

	mu        sync.Mutex
	current   *tls.Certificate
	ip        string
	challenge *tls.Certificate
}

// TLSConfig answers both the phones and the address check.
func (c *Certs) TLSConfig() *tls.Config {
	return &tls.Config{
		MinVersion: tls.VersionTLS12,
		NextProtos: []string{"http/1.1", acme.ALPNProto},
		GetCertificate: func(hello *tls.ClientHelloInfo) (*tls.Certificate, error) {
			c.mu.Lock()
			defer c.mu.Unlock()
			cert := c.current
			if slices.Contains(hello.SupportedProtos, acme.ALPNProto) {
				cert = c.challenge
			}
			if cert == nil {
				return nil, errors.New("no certificate yet")
			}
			return cert, nil
		},
	}
}

// Keep loads the saved certificate and renews it for as long as the node runs.
func (c *Certs) Keep(ctx context.Context) {
	if err := c.load(); err != nil && !errors.Is(err, os.ErrNotExist) {
		log.Printf("saved certificate: %v", err)
	}
	pause := time.Minute
	for {
		wait := time.Hour
		if err := c.renewIfNeeded(ctx); err != nil {
			// Let's Encrypt allows only a few failed checks per hour.
			pause = min(pause*2, time.Hour)
			wait = pause
			log.Printf("certificate: %v; next try in %v", err, wait)
		} else {
			pause = time.Minute
		}
		select {
		case <-ctx.Done():
			return
		case <-time.After(wait):
		}
	}
}

func (c *Certs) renewIfNeeded(ctx context.Context) error {
	ctx, cancel := context.WithTimeout(ctx, 5*time.Minute)
	defer cancel()
	ip, err := c.Address(ctx)
	if err != nil {
		return err
	}
	c.mu.Lock()
	fresh := c.current != nil && c.ip == ip && !needsRenewal(c.current.Leaf, time.Now())
	c.mu.Unlock()
	if fresh {
		return nil
	}
	cert, saved, err := c.order(ctx, ip)
	if err != nil {
		return err
	}
	c.mu.Lock()
	c.current, c.ip = cert, ip
	c.mu.Unlock()
	log.Printf("certificate for %s is valid until %s", ip, cert.Leaf.NotAfter.Format(time.RFC3339))
	return writeFile(c.certFile(), saved)
}

// needsRenewal is true from the middle of the certificate's life: that leaves three days for retries.
func needsRenewal(leaf *x509.Certificate, now time.Time) bool {
	return now.After(leaf.NotBefore.Add(leaf.NotAfter.Sub(leaf.NotBefore) / 2))
}

func (c *Certs) order(ctx context.Context, ip string) (*tls.Certificate, []byte, error) {
	account, err := c.accountKey()
	if err != nil {
		return nil, nil, err
	}
	client := &acme.Client{Key: account, DirectoryURL: c.Directory, HTTPClient: c.Client, UserAgent: "freedomhub-node"}
	if _, err := client.Register(ctx, &acme.Account{}, acme.AcceptTOS); err != nil && !errors.Is(err, acme.ErrAccountAlreadyExists) {
		return nil, nil, fmt.Errorf("account: %w", err)
	}
	order, err := client.AuthorizeOrder(ctx, acme.IPIDs(ip), acme.WithOrderIssuanceProfile("shortlived"))
	if err != nil {
		return nil, nil, fmt.Errorf("order: %w", err)
	}
	for _, url := range order.AuthzURLs {
		if err := c.prove(ctx, client, url, ip); err != nil {
			return nil, nil, err
		}
	}
	if order, err = client.WaitOrder(ctx, order.URI); err != nil {
		return nil, nil, fmt.Errorf("order: %w", err)
	}
	key, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		return nil, nil, err
	}
	csr, err := x509.CreateCertificateRequest(rand.Reader,
		&x509.CertificateRequest{IPAddresses: []net.IP{net.ParseIP(ip)}}, key)
	if err != nil {
		return nil, nil, err
	}
	chain, _, err := client.CreateCertFromOrder(ctx, order, csr, true)
	if err != nil {
		return nil, nil, fmt.Errorf("certificate: %w", err)
	}
	saved, err := encodeKey(key)
	if err != nil {
		return nil, nil, err
	}
	for _, der := range chain {
		saved = append(saved, pem.EncodeToMemory(&pem.Block{Type: "CERTIFICATE", Bytes: der})...)
	}
	cert, err := tls.X509KeyPair(saved, saved)
	if err != nil {
		return nil, nil, err
	}
	return &cert, saved, nil
}

// prove shows the certificate authority that this server really answers at the address.
func (c *Certs) prove(ctx context.Context, client *acme.Client, url, ip string) error {
	authz, err := client.GetAuthorization(ctx, url)
	if err != nil {
		return err
	}
	if authz.Status == acme.StatusValid {
		return nil
	}
	i := slices.IndexFunc(authz.Challenges, func(ch *acme.Challenge) bool { return ch.Type == "tls-alpn-01" })
	if i < 0 {
		return errors.New("the certificate authority offers no check over port 443")
	}
	answer, err := client.TLSALPN01ChallengeCert(authz.Challenges[i].Token, ip)
	if err != nil {
		return err
	}
	c.setChallenge(&answer)
	defer c.setChallenge(nil)
	if _, err := client.Accept(ctx, authz.Challenges[i]); err != nil {
		return err
	}
	if _, err := client.WaitAuthorization(ctx, authz.URI); err != nil {
		return fmt.Errorf("port 443 of %s is not reachable from outside: %w", ip, err)
	}
	return nil
}

func (c *Certs) setChallenge(cert *tls.Certificate) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.challenge = cert
}

func (c *Certs) certFile() string { return filepath.Join(c.State, "node.pem") }

func (c *Certs) load() error {
	data, err := os.ReadFile(c.certFile())
	if err != nil {
		return err
	}
	cert, err := tls.X509KeyPair(data, data)
	if err != nil {
		return err
	}
	if len(cert.Leaf.IPAddresses) != 1 || time.Now().After(cert.Leaf.NotAfter) {
		return nil
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	c.current, c.ip = &cert, cert.Leaf.IPAddresses[0].String()
	return nil
}

func (c *Certs) accountKey() (crypto.Signer, error) {
	path := filepath.Join(c.State, "account.pem")
	data, err := os.ReadFile(path)
	if err == nil {
		block, _ := pem.Decode(data)
		if block == nil {
			return nil, fmt.Errorf("%s is damaged", path)
		}
		return x509.ParseECPrivateKey(block.Bytes)
	}
	if !errors.Is(err, os.ErrNotExist) {
		return nil, err
	}
	key, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		return nil, err
	}
	if data, err = encodeKey(key); err != nil {
		return nil, err
	}
	return key, writeFile(path, data)
}

func encodeKey(key *ecdsa.PrivateKey) ([]byte, error) {
	der, err := x509.MarshalECPrivateKey(key)
	if err != nil {
		return nil, err
	}
	return pem.EncodeToMemory(&pem.Block{Type: "EC PRIVATE KEY", Bytes: der}), nil
}

// writeFile replaces a file at once: a power cut leaves the old one or the new one.
func writeFile(path string, data []byte) error {
	if err := os.WriteFile(path+".new", data, 0o600); err != nil {
		return err
	}
	return os.Rename(path+".new", path)
}

// publicAddress finds the IPv4 address under which the internet sees this server.
func publicAddress(ctx context.Context) (string, error) {
	// Many hosts give the public address to the server itself. No packet is sent here.
	if c, err := net.Dial("udp4", "1.1.1.1:443"); err == nil {
		ap, err := netip.ParseAddrPort(c.LocalAddr().String())
		c.Close()
		if err == nil && isPublic(ap.Addr()) {
			return ap.Addr().String(), nil
		}
	}
	// Others, such as Oracle, keep it outside the server.
	for _, url := range []string{"https://checkip.amazonaws.com", "https://api.ipify.org"} {
		if ip, err := askAddress(ctx, url); err == nil {
			return ip, nil
		}
	}
	return "", errors.New("cannot find the public address of this server")
}

func askAddress(ctx context.Context, url string) (string, error) {
	ctx, cancel := context.WithTimeout(ctx, 10*time.Second)
	defer cancel()
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, url, nil)
	if err != nil {
		return "", err
	}
	res, err := http.DefaultClient.Do(req)
	if err != nil {
		return "", err
	}
	defer res.Body.Close()
	body, err := io.ReadAll(io.LimitReader(res.Body, 100))
	if err != nil {
		return "", err
	}
	ip, err := netip.ParseAddr(strings.TrimSpace(string(body)))
	if err != nil {
		return "", err
	}
	if !ip.Is4() || !isPublic(ip) {
		return "", fmt.Errorf("%s is not a public IPv4 address", ip)
	}
	return ip.String(), nil
}
