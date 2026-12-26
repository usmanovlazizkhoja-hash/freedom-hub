"""Puts a game that consists of many files into both apps: python3 game/folder.py FOLDER_WITH_INDEX_HTML chay

Both apps take the folder games/ whole. A game may not touch the network at all, so its fonts must already be inside
(the games' own Android versions have them), and the page forbids itself everything else.
"""
import pathlib, re, shutil, sys

source, name = pathlib.Path(sys.argv[1]), sys.argv[2]
target = pathlib.Path(__file__).resolve().parent.parent / "games" / name
shutil.rmtree(target, ignore_errors=True)
target.mkdir(parents=True)
page = source if source.is_file() else source / "index.html"
if source.is_dir():
    shutil.copytree(source, target, dirs_exist_ok=True)
text = page.read_text(encoding="utf-8")
own = "'self' freedomgame:"  # The address of a game on iPhone; on Android it is an https page.
rules = (f"default-src 'none'; script-src {own} 'unsafe-inline'; style-src {own} 'unsafe-inline'; "
         f"font-src {own} data:; img-src {own} data: blob:; media-src {own} data: blob:; connect-src {own} data: blob:")
text, count = re.subn("<head>", f'<head>\n<meta http-equiv="Content-Security-Policy" content="{rules}">', text, count=1)
assert count == 1
(target / "index.html").write_text(text, encoding="utf-8")
for file in target.rglob("*"):
    if file.suffix in (".html", ".css", ".js"):
        found = re.findall(r"https?://(?!www\.w3\.org)[\w.-]+", file.read_text(encoding="utf-8"))
        assert not found, (file, found)
    assert file.is_dir() or file.suffix in (".html", ".css", ".js", ".webp", ".woff2"), file
print(name, sum(f.stat().st_size for f in target.rglob("*") if f.is_file()) // 1024, "KB")
