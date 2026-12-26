#!/bin/sh
# Freedom Hub: your own server. build.sh packs this file into the text that a person gives to a hosting company
# (text.sh). `install.sh setup` only starts the work and returns: hosting companies may stop a long script or run
# it before the system has started. The work then runs as a service, and goes on after a failure or a restart.
# While it runs, http://ADDRESS shows its log. Giving the text again updates the server.
set -eu
umask 022
PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
LIB=/usr/local/lib/freedomhub
STATE=/var/lib/freedomhub-install

if [ "${1:-}" = setup ]; then
  mkdir -p "$STATE"
  echo '<!doctype html><meta charset="utf-8"><meta http-equiv="refresh" content="10"><title>Freedom Hub</title><pre>' > "$STATE/index.html"
  echo "Freedom Hub: the installation starts" >> "$STATE/index.html"
  cat > /etc/systemd/system/freedomhub-install.service <<UNIT
[Unit]
Description=Freedom Hub installation
After=network-online.target
Wants=network-online.target freedomhub-log.service
[Service]
Type=oneshot
ExecStart=/bin/sh $LIB/install.sh
Restart=on-failure
RestartSec=60
[Install]
WantedBy=multi-user.target
UNIT
  cat > /etc/systemd/system/freedomhub-log.service <<UNIT
[Unit]
Description=Freedom Hub installation log on port 80
After=network.target
[Service]
ExecStart=/usr/bin/python3 -m http.server 80 --directory $STATE
DynamicUser=yes
AmbientCapabilities=CAP_NET_BIND_SERVICE
CapabilityBoundingSet=CAP_NET_BIND_SERVICE
ProtectHome=yes
RuntimeMaxSec=1d
UNIT
  systemctl daemon-reload || true
  systemctl enable freedomhub-install
  systemctl start --no-block freedomhub-install || true
  exit 0
fi

exec >> "$STATE/index.html" 2>&1
echo "$(date -u) start"
GO=@GO@
case $(uname -m) in
  x86_64) ARCH=amd64 SUM=@SUM_AMD64@ ;;
  aarch64) ARCH=arm64 SUM=@SUM_ARM64@ ;;
  *) echo "Unknown processor"; exit 1 ;;
esac

# Some hosting companies give a server without a working DNS (HOSTKEY did). Ours is added only then.
finds() { for try in 1 2 3 4 5 6; do getent ahostsv4 dl.google.com > /dev/null && return; sleep 5; done; return 1; }
if ! finds; then
  echo "DNS does not work, adding public DNS servers"
  mkdir -p /etc/systemd/resolved.conf.d
  printf '[Resolve]\nDNS=1.1.1.1 8.8.8.8 9.9.9.9\nDomains=~.\n' > /etc/systemd/resolved.conf.d/freedomhub.conf
  systemctl restart systemd-resolved || true
  if ! finds; then
    rm -f /etc/resolv.conf
    printf 'nameserver 1.1.1.1\nnameserver 8.8.8.8\nnameserver 9.9.9.9\n' > /etc/resolv.conf
    if ! finds; then
      echo "DNS still does not work. The network of the server:"
      ip -4 address; ip route; cat /etc/resolv.conf
      curl -sS -o /dev/null --max-time 10 https://1.1.1.1 && echo "The internet works without names" || echo "The internet does not work at all"
      exit 1
    fi
  fi
fi

# Small servers need more memory while the program is being built.
if [ "$(awk '/MemTotal/ {print $2}' /proc/meminfo)" -lt 1800000 ] && [ -z "$(swapon --noheadings)" ]; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

W=$(mktemp -d)
trap 'E=$?; chmod -R u+w "$W"; rm -rf "$W"; [ "$E" = 0 ] || echo "$(date -u) FAILED, the next try is in a minute"' EXIT
cd "$W"
echo "Downloading Go"
curl -fsSL --retry 10 --retry-all-errors -o go.tgz "https://dl.google.com/go/go$GO.linux-$ARCH.tar.gz"
echo "$SUM  go.tgz" | sha256sum -c -
tar -xzf go.tgz
mkdir src
base64 -d <<'SOURCE' | tar -xz -C src
@SOURCE@
SOURCE
echo "Building the node, this takes a few minutes"
export HOME=$W GOPATH=$W/path GOCACHE=$W/cache TMPDIR=$W GOTOOLCHAIN=local CGO_ENABLED=0
for try in 1 2 3 4 5; do (cd src && ../go/bin/go build -p 1 -trimpath -ldflags '-s -w' -o ../node .) && break; sleep 20; done
install -m 755 node /usr/local/bin/freedomhub-node.new
mv /usr/local/bin/freedomhub-node.new /usr/local/bin/freedomhub-node
mkdir -p /etc/freedomhub
tr -d '\r' < "$LIB/users.txt" > /etc/freedomhub/users.txt

cat > /etc/systemd/system/freedomhub.service <<'UNIT'
[Unit]
Description=Freedom Hub node
After=network-online.target
Wants=network-online.target
[Service]
ExecStart=/usr/local/bin/freedomhub-node -listen :443 -users /etc/freedomhub/users.txt -state /var/lib/freedomhub $EXTRA
# Only for tests: EXTRA holds more flags.
Environment=EXTRA=
EnvironmentFile=-/etc/freedomhub/env
Restart=always
RestartSec=5
DynamicUser=yes
StateDirectory=freedomhub
StateDirectoryMode=0700
AmbientCapabilities=CAP_NET_BIND_SERVICE
CapabilityBoundingSet=CAP_NET_BIND_SERVICE
NoNewPrivileges=yes
ProtectSystem=strict
ProtectHome=yes
PrivateTmp=yes
PrivateDevices=yes
ProtectKernelTunables=yes
ProtectKernelModules=yes
ProtectControlGroups=yes
RestrictAddressFamilies=AF_INET AF_INET6 AF_UNIX AF_NETLINK
MemoryDenyWriteExecute=yes
LimitNOFILE=65536
[Install]
WantedBy=multi-user.target
UNIT

# Faster over long distances.
printf 'net.core.default_qdisc=fq\nnet.ipv4.tcp_congestion_control=bbr\n' > /etc/sysctl.d/90-freedomhub.conf
sysctl -q --system || true

# Oracle's Ubuntu closes every port except 22 in the system itself.
if iptables -S INPUT 2>/dev/null | grep -q REJECT; then
  iptables -C INPUT -p tcp --dport 443 -j ACCEPT 2>/dev/null || iptables -I INPUT -p tcp --dport 443 -j ACCEPT
  if command -v netfilter-persistent > /dev/null; then netfilter-persistent save; fi
fi
if command -v ufw > /dev/null && ufw status | grep -q '^Status: active'; then ufw allow 443/tcp; fi

systemctl daemon-reload
systemctl enable freedomhub
systemctl restart freedomhub
systemctl disable freedomhub-install

# The log page goes away only when phones can really connect. Otherwise it shows what the node says.
echo "Getting a certificate"
for try in $(seq 60); do
  if journalctl -u freedomhub --no-pager | grep -q 'is valid until'; then
    echo "$(date -u) Freedom Hub node is installed"
    sleep 15
    systemctl stop freedomhub-log
    exit 0
  fi
  sleep 5
done
echo "The node has no certificate yet:"
journalctl -u freedomhub --no-pager -n 30
