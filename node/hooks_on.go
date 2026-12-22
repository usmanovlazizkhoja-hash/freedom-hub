//go:build hubtest

package main

import (
	"log"
	"net"
	"os"
	"strings"
)

// testHooks is compiled only with "-tags hubtest", for the checks of the iPhone app.
//
//	HUB_TEST_MAP   "name=ip,name=ip": names that only this node can find
//	HUB_TEST_STOP  a name; asking for it switches the node off
func testHooks(cfg *Config) {
	cfg.AllowPrivate = true
	known := map[string]string{}
	for _, pair := range strings.Split(os.Getenv("HUB_TEST_MAP"), ",") {
		if name, ip, ok := strings.Cut(pair, "="); ok {
			known[name] = ip
		}
	}
	stop := os.Getenv("HUB_TEST_STOP")
	cfg.Observe = func(addr string) string {
		log.Printf("tunnel %s", addr)
		host, port, _ := net.SplitHostPort(addr)
		if stop != "" && host == stop {
			log.Print("stopped by the test")
			os.Exit(0)
		}
		if ip, ok := known[host]; ok {
			return net.JoinHostPort(ip, port)
		}
		return addr
	}
}
