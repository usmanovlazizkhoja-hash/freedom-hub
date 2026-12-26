# Freedom Hub

- Interface texts are in simple Russian. Code and comments are in English.
- `ios/project.yml` is the source of the Xcode project; `*.xcodeproj` and `Generated/` are not committed.
- The route is fixed when the app starts and set on a data store before its first page. Never change
  `proxyConfigurations` on a live store: open connections stay on the old route (WebKit bug 316948).
- With a node switched on, nothing may load directly, whatever fails. `testDeadNodeNeverFallsBackToDirect` guards it.
- Never read, export or log cookies and page contents. Do not change the user agent to look like another browser.
- A service's `status` in `catalog.json` becomes `works` only after a check on a real iPhone.
- The iPhone app has no third-party libraries; Android uses only AndroidX.
- Service icons are fetched on the phone: from the sites, like a browser does, and from the App Store (Apple's lookup)
  when a site does not open. Never bundle a logo.
- `enot.html`, `cover.html` and `normal.html` in both apps are made by `game/pack.py` and must be identical. Games of many files
  live once in `games/`, put there by `game/folder.py`; both apps take that folder. Games never touch the network.
- Both apps keep the same features and texts. `catalog.json` in `ios` and `android` must be identical.
- In the interface the node is called "сервер" ("Мой сервер").
- `server/install.sh` runs as root on other people's servers: no secrets in it, only the key's hash. Never build a real node with `-tags hubtest`.
- Every Android release needs the same signing key and a higher `versionCode`. The key is never committed.
