#!/bin/sh
# Freedom Hub: your own server. Give this whole text to the "Cloud config" / "Initialization script" / "User data"
# field when creating a server with Ubuntu 24.04. It holds no secret key, only its fingerprint.
# The log is in /var/log/freedomhub-install.log. Running it again updates the server.
# Plain sh without bash: HOSTKEY takes only a text that starts with #!/bin/sh.
set -eu
exec >> /var/log/freedomhub-install.log 2>&1

USERS='@USERS@'
GO=@GO@
case $(uname -m) in
  x86_64) ARCH=amd64 SUM=@SUM_AMD64@ ;;
  aarch64) ARCH=arm64 SUM=@SUM_ARM64@ ;;
  *) echo "Unknown processor"; exit 1 ;;
esac

# Small servers need more memory while the program is being built.
if [ "$(awk '/MemTotal/ {print $2}' /proc/meminfo)" -lt 1800000 ] && [ -z "$(swapon --noheadings)" ]; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

W=$(mktemp -d)
trap 'chmod -R u+w "$W"; rm -rf "$W"' EXIT
cd "$W"
curl -fsSL --retry 10 --retry-all-errors -o go.tgz "https://dl.google.com/go/go$GO.linux-$ARCH.tar.gz"
echo "$SUM  go.tgz" | sha256sum -c -
tar -xzf go.tgz
mkdir src
base64 -d <<'SOURCE' | tar -xz -C src
@SOURCE@
SOURCE
export HOME=$W GOPATH=$W/path GOCACHE=$W/cache TMPDIR=$W GOTOOLCHAIN=local CGO_ENABLED=0
for try in 1 2 3 4 5; do (cd src && ../go/bin/go build -p 1 -trimpath -ldflags '-s -w' -o ../node .) && break; sleep 20; done
install -m 755 node /usr/local/bin/freedomhub-node.new
mv /usr/local/bin/freedomhub-node.new /usr/local/bin/freedomhub-node
mkdir -p /etc/freedomhub
echo "$USERS" > /etc/freedomhub/users.txt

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
echo "Freedom Hub node is installed"
