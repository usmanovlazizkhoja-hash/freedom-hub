#!/bin/sh
# Makes the certificate of the test site and of the test node. Debug builds trust it, release builds do not.
# Usage: test-cert.sh folder   (tls.key and tls.crt go there)
set -e
D=hub-check.example.com
openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj "/CN=localhost" \
  -addext "subjectAltName=DNS:localhost,DNS:site.$D,DNS:hidden.$D,DNS:hidden6.$D,DNS:control.$D,IP:127.0.0.1,IP:10.0.2.2" \
  -addext "extendedKeyUsage=serverAuth" -keyout "$1/tls.key" -out "$1/tls.crt"
mkdir -p "$(dirname "$0")/app/src/debug/res/raw"
cp "$1/tls.crt" "$(dirname "$0")/app/src/debug/res/raw/test_site.pem"
