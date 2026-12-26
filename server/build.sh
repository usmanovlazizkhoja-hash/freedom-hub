#!/bin/bash
# Puts the node's source into install.sh, that into text.sh, and the text into the page for the person: ./build.sh OUTPUT_FOLDER
set -euo pipefail
cd "$(dirname "$0")"
OUT=${1:?output folder}
mkdir -p "$OUT"
python3 - "$OUT" <<'PY'
import base64, gzip, io, json, pathlib, sys, tarfile

GO = "1.27.5"
SUMS = {"AMD64": "174b28eaedab04ef98bf14ee72d24122d14f66fcde618c76028b61d9f88fff91",
        "ARM64": "6646f0fca41f88090aef3ebbfc2b93a80b33c329f16f8a140302809eea0ebbdb"}
FILES = ["auth.go", "cert.go", "hooks_off.go", "main.go", "node.go", "probe.go", "probe.html", "go.mod", "go.sum"]

tar = io.BytesIO()
with tarfile.open(fileobj=tar, mode="w") as t:
    for name in FILES:
        data = pathlib.Path("../node", name).read_bytes()
        info = tarfile.TarInfo(name)
        info.size = len(data)
        t.addfile(info, io.BytesIO(data))
source = base64.encodebytes(gzip.compress(tar.getvalue(), 9, mtime=0)).decode().replace("\n", "")
source = "\n".join(source[i:i + 160] for i in range(0, len(source), 160))

script = pathlib.Path("install.sh").read_text().replace("@GO@", GO).replace("@SOURCE@", source)
for name, value in SUMS.items():
    script = script.replace(f"@SUM_{name}@", value)
# Forms of hosting companies may end lines like Windows does. A "#" at the end of each line of text.sh hides that.
packed = base64.b64encode(gzip.compress(script.encode(), 9, mtime=0)).decode()
script = pathlib.Path("text.sh").read_text().replace("@INSTALL@", packed)
# Hetzner takes 32 KiB. Oracle takes 32,000 bytes after base64.
assert len(script) < 22_000, len(script)
# The same in the other form, for fields that take only #cloud-config, such as "Cloud init script" of HOSTKEY.
cloud = pathlib.Path("cloud.yml").read_text().replace("@INSTALL@", packed)
out = pathlib.Path(sys.argv[1])
(out / "install.sh").write_text(script)
page = pathlib.Path("page.html").read_text()
page = page.replace("/*QR*/", pathlib.Path("qrcode.js").read_text())
page = page.replace("/*SCRIPT*/", json.dumps(script).replace("</", "<\\/"))
page = page.replace("/*CLOUD*/", json.dumps(cloud).replace("</", "<\\/"))
(out / "Freedom-Hub-Server.html").write_text(page)
print("script", len(script), "bytes; page", len(page), "bytes")
PY
