//go:build !hubtest

package main

// testHooks does nothing in a real node.
func testHooks(*Config) {}
