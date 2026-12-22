# Freedom Hub

- Interface texts are in simple Russian. Code and comments are in English.
- `ios/project.yml` is the source of the Xcode project; `*.xcodeproj` and `Generated/` are not committed.
- The route is fixed when the app starts and set on a data store before its first page. Never change
  `proxyConfigurations` on a live store: open connections stay on the old route (WebKit bug 316948).
- With a node switched on, nothing may load directly, whatever fails. `testDeadNodeNeverFallsBackToDirect` guards it.
- Never read, export or log cookies and page contents. Do not change the user agent to look like another browser.
- A service's `status` in `catalog.json` becomes `works` only after a check on a real iPhone.
- The app has no third-party libraries. Service logos are not used.
