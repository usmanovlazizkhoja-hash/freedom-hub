package main

import (
	"crypto/rand"
	"crypto/sha256"
	_ "embed"
	"encoding/hex"
	"net/http"
	"strconv"
	"strings"
)

// Some networks let a connection start and freeze it after a few kilobytes. The probe page shows whether this
// happens between a phone and this server. It needs no app and opens no other site.
//
//go:embed probe.html
var probePage []byte

const probeSize = 1 << 20

// probePath is known only to the owner of the key, so a stranger who scans the server finds nothing there.
// The path does not reveal the key and does not open the node.
func probePath(sum [sha256.Size]byte) string {
	path := sha256.Sum256([]byte("probe:" + hex.EncodeToString(sum[:])))
	return "/" + hex.EncodeToString(path[:12])
}

// probe answers a request for the probe page and reports whether it was one.
func (n *Node) probe(w http.ResponseWriter, r *http.Request) bool {
	if r.Method != http.MethodGet || r.URL.Host != "" {
		return false
	}
	path, wantsData := strings.CutSuffix(r.URL.Path, "/data")
	if !n.probes[path] {
		return false
	}
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Referrer-Policy", "no-referrer")
	if !wantsData {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		w.Write(probePage)
		return true
	}
	w.Header().Set("Content-Type", "application/octet-stream")
	w.Header().Set("Content-Length", strconv.Itoa(probeSize))
	block := make([]byte, 16<<10)
	rand.Read(block)
	for sent := 0; sent < probeSize; sent += len(block) {
		if _, err := w.Write(block); err != nil {
			break
		}
	}
	return true
}
