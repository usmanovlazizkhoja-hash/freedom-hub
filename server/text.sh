#!/bin/sh
# Freedom Hub: your own server on Ubuntu 24.04. No secret key here, only its fingerprint. The log: http://ADDRESS #
mkdir -p /usr/local/lib/freedomhub #
echo '@USERS@' > /usr/local/lib/freedomhub/users.txt #
echo '@INSTALL@' | base64 -d | gunzip > /usr/local/lib/freedomhub/install.new #
mv /usr/local/lib/freedomhub/install.new /usr/local/lib/freedomhub/install.sh #
sh /usr/local/lib/freedomhub/install.sh setup #
