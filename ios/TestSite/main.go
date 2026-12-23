// Command testsite is a small website for the checks of the iPhone app. It also counts
// UDP packets, which show traffic that went around the node.
package main

import (
	"bufio"
	"bytes"
	"crypto/sha1"
	"encoding/base64"
	"encoding/binary"
	"fmt"
	"image"
	"image/png"
	"io"
	"log"
	"net"
	"net/http"
	"os"
	"sync/atomic"
	"time"
)

var stun, quic atomic.Int64

func main() {
	addr := os.Args[1] // host:port, certificate, key
	count := func(port string, n *atomic.Int64) {
		c, err := net.ListenPacket("udp", port)
		if err != nil {
			log.Fatal(err)
		}
		buf := make([]byte, 2048)
		for {
			if _, from, err := c.ReadFrom(buf); err == nil {
				log.Printf("udp %s from %s", port, from)
				n.Add(1)
			}
		}
	}
	_, port, _ := net.SplitHostPort(addr)
	go count(":3478", &stun)
	go count(":"+port, &quic)

	big := bytes.Repeat([]byte("0123456789abcdef"), 20<<20/16)
	mux := http.NewServeMux()
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		// Invites the browser to continue over HTTP/3, which runs on UDP.
		w.Header().Set("Alt-Svc", `h3=":`+port+`"; ma=3600`)
		io.WriteString(w, "<!doctype html><title>Hub test</title><p>"+r.URL.Path)
	})
	// Counts visits in both kinds of storage a sign-in may use.
	mux.HandleFunc("/visits", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		io.WriteString(w, `<!doctype html><title>Visits</title><p id=p><script>
const a = 1 + Number(localStorage.getItem("n")), b = 1 + Number((document.cookie.match(/n=(\d+)/) || [])[1] || 0)
localStorage.setItem("n", a); document.cookie = "n=" + b + "; max-age=3600; secure"
p.textContent = "Visit " + a + " and " + b</script>`)
	})
	// A page for computers that hides what does not fit.
	mux.HandleFunc("/wide", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		io.WriteString(w, `<!doctype html><title>Wide</title><meta name=viewport content="width=device-width, initial-scale=1">
<style>body{margin:0;overflow:hidden}</style><div style="width:100vw;overflow:hidden"><p id=p style="min-width:700px">Wide page</div>`)
	})
	mux.HandleFunc("/icon", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		io.WriteString(w, `<!doctype html><title>Icon</title><link rel=icon sizes=16x16 href=/none.png><link rel="apple-touch-icon" href="/icon.png">`)
	})
	mux.HandleFunc("/icon.png", func(w http.ResponseWriter, r *http.Request) {
		picture := image.NewGray(image.Rect(0, 0, 64, 64))
		png.Encode(w, picture)
	})
	// Accepts the visit and says nothing.
	mux.HandleFunc("/silent", func(w http.ResponseWriter, r *http.Request) { <-r.Context().Done() })
	mux.HandleFunc("/proto", func(w http.ResponseWriter, r *http.Request) { io.WriteString(w, r.Proto) })
	mux.HandleFunc("/udp", func(w http.ResponseWriter, r *http.Request) {
		fmt.Fprintf(w, `{"stun":%d,"quic":%d}`, stun.Load(), quic.Load())
	})
	mux.HandleFunc("/big", func(w http.ResponseWriter, r *http.Request) {
		http.ServeContent(w, r, "big.bin", time.Unix(1, 0), bytes.NewReader(big))
	})
	mux.HandleFunc("/file", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Disposition", `attachment; filename="../report.bin"`)
		w.Write(big)
	})
	mux.HandleFunc("/slow", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Disposition", `attachment; filename="slow.bin"`)
		w.Header().Set("Content-Length", "10000000")
		for r.Context().Err() == nil {
			w.Write(big[:1000])
			w.(http.Flusher).Flush()
			time.Sleep(100 * time.Millisecond)
		}
	})
	mux.HandleFunc("/cut", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Disposition", `attachment; filename="cut.bin"`)
		w.Header().Set("Content-Length", "1000000")
		w.Write(big[:1000])
		w.(http.Flusher).Flush()
		time.Sleep(time.Second)
		panic(http.ErrAbortHandler)
	})
	// Sends the browser to http and, over https, back here again.
	mux.HandleFunc("/insecure", func(w http.ResponseWriter, r *http.Request) {
		http.Redirect(w, r, "http://"+r.Host+"/insecure", http.StatusFound)
	})
	mux.HandleFunc("/ws", echo)
	log.Fatal(http.ListenAndServeTLS(addr, os.Args[2], os.Args[3], mux))
}

// echo answers one short WebSocket message with the same text.
func echo(w http.ResponseWriter, r *http.Request) {
	sum := sha1.Sum([]byte(r.Header.Get("Sec-WebSocket-Key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"))
	conn, buf, err := http.NewResponseController(w).Hijack()
	if err != nil {
		http.Error(w, err.Error(), http.StatusBadRequest)
		return
	}
	defer conn.Close()
	fmt.Fprintf(conn, "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: %s\r\n\r\n",
		base64.StdEncoding.EncodeToString(sum[:]))
	text, err := frame(buf.Reader)
	if err != nil {
		return
	}
	conn.Write(append([]byte{0x81, byte(len(text))}, text...))
	time.Sleep(time.Second)
}

func frame(r *bufio.Reader) ([]byte, error) {
	var head struct {
		Op, Len byte
		Mask    [4]byte
	}
	if err := binary.Read(r, binary.BigEndian, &head); err != nil {
		return nil, err
	}
	text := make([]byte, head.Len&0x7f)
	if _, err := io.ReadFull(r, text); err != nil {
		return nil, err
	}
	for i := range text {
		text[i] ^= head.Mask[i%4]
	}
	return text, nil
}
