// Command node is the Freedom Hub network node.
//
//	node newkey NAME                 print a new key and the line for the users file
//	node -users users.txt [flags]    run the node
package main

import (
	"context"
	"crypto/tls"
	"errors"
	"flag"
	"fmt"
	"log"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"
)

func main() {
	if len(os.Args) == 3 && os.Args[1] == "newkey" {
		key, line, err := NewKey(os.Args[2])
		if err != nil {
			log.Fatal(err)
		}
		fmt.Printf("Key for the app (shown once): %s\nLine for the users file:      %s\n", key, line)
		return
	}
	listen := flag.String("listen", ":8443", "address to listen on")
	usersPath := flag.String("users", "users.txt", "file with name:sha256 lines")
	cert := flag.String("cert", "", "TLS certificate file")
	key := flag.String("key", "", "TLS key file")
	insecure := flag.Bool("insecure", false, "run without TLS; tests only, keys and site names travel in the open")
	max := flag.Int("max-per-user", 200, "simultaneous connections for one user")
	idle := flag.Duration("idle", 10*time.Minute, "close a connection after this long without traffic")
	private := flag.Bool("test-allow-private", false, "tests only: allow local destinations")
	logDest := flag.Bool("test-log-destinations", false, "tests only: write site names to the log")
	flag.Parse()

	if !*insecure && (*cert == "" || *key == "") {
		log.Fatal("-cert and -key are required (or -insecure for a local test)")
	}
	f, err := os.Open(*usersPath)
	if err != nil {
		log.Fatal(err)
	}
	users, err := ParseUsers(f)
	f.Close()
	if err != nil {
		log.Fatalf("%s: %v", *usersPath, err)
	}
	if len(users) == 0 {
		log.Fatal("the users file is empty, nobody could connect")
	}

	node := NewNode(Config{Users: users, MaxPerUser: *max, IdleTimeout: *idle,
		AllowPrivate: *private, LogDestinations: *logDest})
	srv := &http.Server{
		Addr: *listen, Handler: node, ReadHeaderTimeout: 10 * time.Second, IdleTimeout: time.Minute,
		MaxHeaderBytes: 16 << 10,
		TLSConfig:      &tls.Config{MinVersion: tls.VersionTLS12},
		// CONNECT tunnels take over the connection, which only HTTP/1.1 allows.
		TLSNextProto: map[string]func(*http.Server, *tls.Conn, http.Handler){},
	}
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	go func() {
		for range time.Tick(time.Minute) {
			log.Printf("active=%d opened=%d bytes=%d", node.activeTunnels(), node.Tunnels.Load(), node.Bytes.Load())
		}
	}()
	go func() {
		<-ctx.Done()
		c, cancel := context.WithTimeout(context.Background(), 5*time.Second)
		defer cancel()
		srv.Shutdown(c)
	}()
	log.Printf("node listens on %s, users: %d", *listen, len(users))
	if *insecure {
		err = srv.ListenAndServe()
	} else {
		err = srv.ListenAndServeTLS(*cert, *key)
	}
	if !errors.Is(err, http.ErrServerClosed) {
		log.Fatal(err)
	}
}
