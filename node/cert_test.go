package main

import (
	"context"
	"crypto/tls"
	"crypto/x509"
	"net/http"
	"os"
	"testing"
	"time"
)

// Runs against Pebble, the small test copy of Let's Encrypt. See .github/workflows/node.yml.
func TestCertificateForAddress(t *testing.T) {
	directory := os.Getenv("HUB_TEST_ACME")
	if directory == "" {
		t.Skip("HUB_TEST_ACME is not set")
	}
	ca, err := os.ReadFile(os.Getenv("HUB_TEST_ACME_CA"))
	if err != nil {
		t.Fatal(err)
	}
	roots := x509.NewCertPool()
	roots.AppendCertsFromPEM(ca)
	const ip = "127.0.0.1"
	state := t.TempDir()
	fresh := func() *Certs {
		return &Certs{Directory: directory, State: state,
			Address: func(context.Context) (string, error) { return ip, nil },
			Client:  &http.Client{Transport: &http.Transport{TLSClientConfig: &tls.Config{RootCAs: roots}}}}
	}
	certs := fresh()
	// The port where Pebble looks for the answer.
	l, err := tls.Listen("tcp", ip+":5001", certs.TLSConfig())
	if err != nil {
		t.Fatal(err)
	}
	defer l.Close()
	go http.Serve(l, http.NotFoundHandler())

	if _, err := tls.Dial("tcp", l.Addr().String(), &tls.Config{InsecureSkipVerify: true}); err == nil {
		t.Fatal("answered before there was a certificate")
	}
	if err := certs.renewIfNeeded(t.Context()); err != nil {
		t.Fatal(err)
	}
	c, err := tls.Dial("tcp", l.Addr().String(), &tls.Config{InsecureSkipVerify: true})
	if err != nil {
		t.Fatal(err)
	}
	leaf := c.ConnectionState().PeerCertificates[0]
	c.Close()
	if err := leaf.VerifyHostname(ip); err != nil {
		t.Fatal(err)
	}
	if life := leaf.NotAfter.Sub(leaf.NotBefore); life > 7*24*time.Hour {
		t.Fatalf("not a short certificate: %v", life)
	}

	// After a restart the saved certificate is used and no new one is ordered.
	again := fresh()
	if err := again.load(); err != nil {
		t.Fatal(err)
	}
	again.Directory = "https://127.0.0.1:1/"
	if err := again.renewIfNeeded(t.Context()); err != nil {
		t.Fatal(err)
	}
	if !again.current.Leaf.Equal(leaf) {
		t.Fatal("another certificate after a restart")
	}
	// A server with a new address needs a new certificate.
	again.Address = func(context.Context) (string, error) { return "127.0.0.2", nil }
	if err := again.renewIfNeeded(t.Context()); err == nil {
		t.Fatal("kept a certificate for another address")
	}
}

func TestRenewalStartsInTheMiddle(t *testing.T) {
	start := time.Date(2026, 1, 1, 0, 0, 0, 0, time.UTC)
	leaf := &x509.Certificate{NotBefore: start, NotAfter: start.Add(160 * time.Hour)}
	if needsRenewal(leaf, start.Add(79*time.Hour)) || !needsRenewal(leaf, start.Add(81*time.Hour)) {
		t.Fatal("wrong time of renewal")
	}
}
