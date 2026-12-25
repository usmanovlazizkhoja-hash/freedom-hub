"""Puts a version of a game into both apps: python3 game/pack.py Enot.html enot, or Pod-prikrytiem.html cover,
or game.html of the Android version of The New Normal, normal

A game may not touch the network at all: with the person's server switched on nothing may load directly.
So its fonts (both under the SIL Open Font License) are placed inside, and the page forbids itself everything else.
Needs: pip install fonttools brotli
"""
import base64, io, pathlib, re, sys, urllib.request
from fontTools import subset
from fontTools.ttLib import TTFont

root = pathlib.Path(__file__).resolve().parent.parent
page = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
link = re.search(r'<link[^>]*href="(https://fonts\.googleapis\.com/css2[^"]*)"[^>]*>', page)
styles = urllib.request.urlopen(link[1].replace("&amp;", "&")).read().decode() if link else ""
letters = [*range(0x20, 0x7F), *range(0xA0, 0x100), *range(0x400, 0x460), 0x2013, 0x2014, 0x2018, 0x2019,
           0x201C, 0x201D, 0x201E, 0x2026, 0x20AC, 0x2116, 0x2190, 0x2192, 0x2212, 0xD7]


def inside(match):
    font = TTFont(io.BytesIO(urllib.request.urlopen(match[1]).read()))
    cutter = subset.Subsetter(subset.Options(layout_features=["*"]))
    cutter.populate(unicodes=letters)
    cutter.subset(font)
    font.flavor = "woff2"
    out = io.BytesIO()
    font.save(out)
    return f"url(data:font/woff2;base64,{base64.b64encode(out.getvalue()).decode()}) format('woff2')"


styles = re.sub(r"url\((https://[^)]+)\) format\('\w+'\)", inside, styles)
rules = "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; font-src data:; img-src data: blob:; media-src data: blob:"
if link:
    page = page.replace(link[0], f"<style>{styles}</style>")
if "NN.save" in page:
    # The apps save the progress of every game with save(), the tests look at S.
    page = page.replace("</body>", "<script>var S = NN.S, save = () => NN.save()</script>\n</body>")
page = re.sub(r'<link rel="preconnect"[^>]*>\s*', "", page)
page = page.replace("<head>", f'<head>\n<meta http-equiv="Content-Security-Policy" content="{rules}">', 1)
assert "Content-Security-Policy" in page and not re.search(r'(?:src|href)="http|url\(http', page)
for place in ("ios/Sources/Resources", "android/app/src/main/assets"):
    (root / place / f"{sys.argv[2]}.html").write_text(page, encoding="utf-8")
print(len(page) // 1024, "KB")
