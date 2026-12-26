import SwiftUI
import WebKit
import XCTest
@testable import FreedomHub

/// SwiftUI has a `Tab` too.
private typealias Tab = FreedomHub.Tab

/// Checks with our own test site (ios/TestSite) and test nodes, see .github/workflows/ios.yml.
/// "hidden" and "hidden6" can be found only by the node: the phone itself cannot look them up.
@MainActor
final class TrafficTests: XCTestCase {
    private let env = ProcessInfo.processInfo.environment
    private var folder: URL!

    override func setUp() async throws {
        folder = URL.temporaryDirectory.appending(path: UUID().uuidString)
        try XCTSkipIf(env["HUB_SITE_PORT"] == nil, "no test site")
    }

    private func page(_ name: String, _ path: String = "/") -> URL {
        URL(string: "https://\(name).hub-check.example.com:\(env["HUB_SITE_PORT"]!)\(path)")!
    }

    private func node(_ port: String, encrypted: Bool) -> Route {
        .node(NodeAddress(host: "localhost", port: Int(env[port]!)!, user: env["HUB_NODE_USER"]!, encrypted: encrypted),
              key: env["HUB_NODE_KEY"]!)
    }

    private var node: Route { node("HUB_NODE_TLS_PORT", encrypted: true) }

    private func browser(_ route: Route) -> Browser {
        Browser(library: Library(file: folder.appending(path: "library.json")),
                downloads: Downloads(folder: folder.appending(path: "Downloads")), route: route)
    }

    private func waitUntil(_ what: String, until done: () async throws -> Bool) async throws {
        let end = Date.now.addingTimeInterval(40)
        while Date.now < end {
            if try await done() { return }
            try await Task.sleep(for: .milliseconds(200))
        }
        XCTFail("waited too long: " + what)
    }

    private func visit(_ url: URL, in service: Service? = nil, _ browser: Browser) async throws -> Tab {
        let before = Set(browser.tabs.map(\.id))
        browser.open(url, in: service ?? .own(name: "test", url: url))
        let tab = try XCTUnwrap(browser.tabs.first { !before.contains($0.id) })
        try await waitUntil("page") { tab.problem != nil || (!tab.isLoading && !tab.title.isEmpty) }
        return tab
    }

    private func script(_ code: String, _ tab: Tab) async throws -> String {
        let view = try XCTUnwrap(tab.webView)
        return try await view.callAsyncJavaScript(code, contentWorld: .page) as? String ?? "nothing"
    }

    private func udp(_ tab: Tab) async throws -> [String: Int] {
        let text = try await script("return await (await fetch('/udp', {cache: 'no-store'})).text()", tab)
        return try JSONDecoder().decode([String: Int].self, from: Data(text.utf8))
    }

    // MARK: Traffic

    func testNodeLooksUpNamesAndReachesIPv6() async throws {
        let browser = browser(node)
        for name in ["hidden", "hidden6"] {
            let tab = try await visit(page(name), browser)
            XCTAssertNil(tab.problem, name)
            XCTAssertEqual(tab.title, "Hub test", name)
        }
        browser.closeAll()
    }

    /// The control for the DNS record: without a node the phone does ask for the name.
    func testPhoneLooksUpNamesWithoutNode() async throws {
        let browser = browser(.direct)
        let tab = try await visit(page("control"), browser)
        XCTAssertEqual(tab.problem, .notFound)
        browser.closeAll()
    }

    func testRequestsSocketsAndStreamsUseNode() async throws {
        let browser = browser(node)
        let tab = try await visit(page("hidden"), browser)
        let before = try await udp(tab)
        let proto = try await script("return await (await fetch('/proto', {cache: 'no-store'})).text()", tab)
        XCTAssertEqual(proto, "HTTP/2.0")
        let echo = try await script("""
            return await new Promise((done) => {
                const socket = new WebSocket('wss://' + location.host + '/ws')
                socket.onopen = () => socket.send('ping')
                socket.onmessage = (event) => done(event.data)
                socket.onerror = () => done('error')
            })
            """, tab)
        XCTAssertEqual(echo, "ping")
        let size = try await script("return String((await (await fetch('/big')).arrayBuffer()).byteLength)", tab)
        XCTAssertEqual(size, String(20 << 20))
        let part = try await script("""
            const answer = await fetch('/big', {headers: {Range: 'bytes=16-31'}, cache: 'no-store'})
            return answer.status + ' ' + await answer.text()
            """, tab)
        XCTAssertEqual(part, "206 0123456789abcdef")
        // The site offers HTTP/3. Several new visits give the browser every chance to try it.
        for _ in 0..<4 {
            tab.reload()
            try await Task.sleep(for: .seconds(1))
        }
        let after = try await udp(tab)
        XCTAssertEqual(before["quic"], after["quic"], "HTTP/3 went around the node")
        browser.closeAll()
    }

    func testVideoCallsCannotGoAroundNode() async throws {
        let ask = """
            const frame = document.body.appendChild(document.createElement('iframe'))
            const popup = document.createElement('iframe')
            popup.srcdoc = '<p>x'
            document.body.appendChild(popup)
            const early = typeof popup.contentWindow.RTCPeerConnection
            await new Promise((done) => setTimeout(done, 1000))
            return [typeof RTCPeerConnection, typeof frame.contentWindow.RTCPeerConnection, early,
                typeof popup.contentWindow.RTCPeerConnection].join(' ') + (window.WebTransport ? ' transport' : '')
            """
        let direct = browser(.direct), hidden = browser(node)
        let open1 = try await visit(page("site"), direct), open2 = try await visit(page("hidden"), hidden)
        let allowed = try await script(ask, open1), blocked = try await script(ask, open2)
        XCTAssertTrue(allowed.hasPrefix("function function function function"), allowed)
        XCTAssertEqual(blocked, "undefined undefined undefined undefined")

        // Why this is needed: the same store and node, only without our switch.
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = try XCTUnwrap(hidden.stores.store(open2.service))
        let bare = WKWebView(frame: .zero, configuration: configuration)
        bare.load(URLRequest(url: page("hidden")))
        try await waitUntil("bare page") { !bare.isLoading && bare.title == "Hub test" }
        let before = try await udp(open2)
        _ = try await bare.callAsyncJavaScript("""
            const call = new RTCPeerConnection({iceServers: [{urls: 'stun:127.0.0.1:3478'}]})
            call.createDataChannel('x')
            await call.setLocalDescription(await call.createOffer())
            await new Promise((done) => setTimeout(done, 4000))
            return ''
            """, contentWorld: .page)
        let after = try await udp(open2)
        print("HUB calls without the switch sent \((after["stun"] ?? 0) - (before["stun"] ?? 0)) packets around the node")
        direct.closeAll()
        hidden.closeAll()
    }

    func testNodeLostInTheMiddle() async throws {
        let browser = browser(node("HUB_NODE_STOP_PORT", encrypted: false))
        let tab = try await visit(page("site"), browser)
        XCTAssertEqual(tab.title, "Hub test")
        _ = try await visit(page("stop"), browser) // this name switches the node off
        tab.reload()
        try await waitUntil("a message about the node") { tab.problem == .nodeUnavailable }
        // This page could be reached directly, so opening it would be a leak.
        let other = try await visit(page("site"), browser)
        XCTAssertEqual(other.problem, .nodeUnavailable)
        browser.closeAll()
    }

    // MARK: Sign-ins, crashes, addresses and downloads

    func testSignInsAreSeparateSurviveAndClear() async throws {
        let read = "return (localStorage.getItem('user') ?? 'none') + ' ' + (document.cookie || 'none')"
        let one = Service.own(name: "one", url: page("site")), two = Service.own(name: "two", url: page("site"))
        let first = browser(.direct)
        for service in [one, two] {
            let tab = try await visit(page("site"), in: service, first)
            let empty = try await script(read, tab)
            XCTAssertEqual(empty, "none none")
            _ = try await script("""
                localStorage.setItem('user', '\(service.name)')
                document.cookie = 'user=\(service.name); max-age=3600; secure'
                return ''
                """, tab)
        }
        first.closeAll()

        let second = browser(.direct)
        for service in [one, two] {
            let tab = try await visit(page("site"), in: service, second)
            let kept = try await script(read, tab)
            XCTAssertEqual(kept, "\(service.name) user=\(service.name)")
        }
        await second.clear(one)
        XCTAssertEqual(second.tabs.map(\.service.id), [two.id])
        let cleared = try await visit(page("site"), in: one, second)
        let gone = try await script(read, cleared), other = try await script(read, second.tabs[0])
        XCTAssertEqual(gone, "none none")
        XCTAssertEqual(other, "two user=two")
        await second.clear(one)
        await second.clear(two)
    }

    func testTabComesBackAfterItsPageCrashes() async throws {
        let browser = browser(.direct)
        let tab = try await visit(page("site", "/deep"), browser)
        // The simulator lets us end the page's process from outside, as iOS does when memory runs out.
        let process = try XCTUnwrap(tab.webView?.value(forKey: "_webProcessIdentifier") as? Int32)
        XCTAssertGreaterThan(process, 1)
        XCTAssertEqual(kill(process, SIGKILL), 0)
        try await waitUntil("crash") { tab.problem == .crashed }
        tab.reload()
        try await waitUntil("page after crash") { tab.problem == nil && tab.webView != nil && !tab.isLoading && tab.title == "Hub test" }
        XCTAssertEqual(tab.url.path(), "/deep")
        browser.closeAll()
    }

    func testComputerPagesFitTheScreen() async throws {
        let browser = browser(.direct)
        let tab = try await visit(page("site", "/wide"), browser)
        // The width of a page means something only on a real screen.
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 402, height: 874))
        let view = try XCTUnwrap(tab.webView)
        view.frame = window.bounds
        window.addSubview(view)
        window.isHidden = false
        defer { window.isHidden = true }
        tab.toggleDesktop()
        defer { print("wide page: zoom", view.scrollView.zoomScale, view.scrollView.minimumZoomScale, view.scrollView.contentSize) }
        func isWhole() async -> Bool {
            // "full" is 100vw wide, as the pages of WhatsApp are.
            let width = try? await script("""
                const root = document.documentElement
                if (!document.getElementById("full")) {
                    const full = document.createElement("div")
                    full.id = "full"
                    full.style.width = "100vw"
                    document.body.append(full)
                }
                return String(root.clientWidth >= 700 && root.scrollWidth <= root.clientWidth + 1
                    && document.getElementById("full").getBoundingClientRect().width >= 699)
                """, tab)
            // The page knows its new width a moment before the screen does.
            return width == "true" && view.scrollView.contentSize.width <= window.bounds.width + 1
        }
        try await waitUntil("the whole width") { await isWhole() }

        // A window opened by the page has its own scripts. The page must keep its own too.
        view.configuration.preferences.javaScriptCanOpenWindowsAutomatically = true
        _ = try await view.evaluateJavaScript("void open('/window')")
        try await waitUntil("window") { browser.tabs.count == 2 && browser.selected?.title == "Hub test" }
        browser.close(try XCTUnwrap(browser.selected))
        tab.open(page("site", "/wide?again"))
        try await waitUntil("the second page") { !tab.isLoading && tab.title == "Wide" }
        try await waitUntil("the whole width after a window") { await isWhole() }
        browser.closeAll()
    }

    /// A known service whose site does not exist or stays silent, as in a network that closes it.
    func testClosedServiceIsExplainedAndHasAnIcon() async throws {
        var service = Service.own(name: "TikTok", url: URL(string: "https://closed.invalid/")!)
        service.appStore = 835599320
        let direct = browser(.direct)
        let tab = try await visit(service.url, in: service, direct)
        XCTAssertTrue(tab.seemsClosed)
        let through = browser(node)
        let other = try await visit(service.url, in: service, through)
        XCTAssertNotNil(other.problem)
        XCTAssertFalse(other.seemsClosed)
        let icons = Icons(route: .direct, folder: folder.appending(path: "Store"))
        await icons.refresh([service])
        XCTAssertNotNil(icons.images[service.id])
        if let screens = ProcessInfo.processInfo.environment["HUB_SCREENS"] {
            let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.first as? UIWindowScene)
            let window = UIWindow(windowScene: scene)
            window.rootViewController = UIHostingController(rootView: ClosedView(service: service, retry: {}, showServer: {})
                .environment(icons).preferredColorScheme(.dark))
            window.makeKeyAndVisible()
            try await Task.sleep(for: .seconds(1))
            let picture = UIGraphicsImageRenderer(bounds: window.bounds).image { _ in
                window.drawHierarchy(in: window.bounds, afterScreenUpdates: true)
            }
            try picture.pngData()?.write(to: URL(filePath: screens).appending(path: "7-closed.png"))
            window.isHidden = true
        }
        direct.closeAll()
        through.closeAll()
    }

    func testSilentSiteIsExplained() async throws {
        let browser = browser(.direct)
        let tab = try await visit(page("site", "/silent"), browser)
        XCTAssertEqual(tab.problem, .slow)
        XCTAssertFalse(tab.isSecure)
        tab.open(page("site"))
        try await waitUntil("page") { tab.problem == nil && tab.title == "Hub test" && tab.isSecure }
        browser.closeAll()
    }

    func testIconComesFromTheSiteThroughNode() async throws {
        let icons = Icons(route: node, folder: folder.appending(path: "Icons"))
        let service = Service.own(name: "icon", url: page("hidden", "/icon"))
        await icons.refresh([service])
        XCTAssertNotNil(icons.images[service.id])
        XCTAssertNotNil(Icons(route: node, folder: folder.appending(path: "Icons")).images[service.id])
        let blocked = Icons(route: .blocked, folder: folder.appending(path: "None"))
        await blocked.refresh([service])
        XCTAssertTrue(blocked.images.isEmpty)
    }

    /// Not a check but a record for people: which sites give an icon here and how WhatsApp fits.
    func testRealSitesGiveTheirIcons() async throws {
        let services = Catalog.bundled().services
        let icons = Icons(route: .direct, folder: folder.appending(path: "Real"))
        await icons.refresh(services)
        print("HUB icons:", services.filter { icons.images[$0.id] != nil }.map(\.id), "none:", services.filter { icons.images[$0.id] == nil }.map(\.id))
        XCTAssertGreaterThan(icons.images.count, services.count / 2)
    }

    func testGamesKeepTheirProgress() async throws {
        for game in Game.all where !game.isFolder {
            func opened() async throws -> GamePage {
                let page = GamePage(game)
                try await waitUntil("the game") {
                    (try? await page.view.evaluateJavaScript("typeof S == 'object' && typeof save == 'function'")) as? Bool == true
                }
                return page
            }
            let first = try await opened()
            _ = try await first.view.evaluateJavaScript("S.mute = true; true")
            await first.save()
            let second = try await opened()
            let kept = try await second.view.evaluateJavaScript("S.mute") as? Bool
            XCTAssertEqual(kept, true, game.id)
            _ = try await second.view.evaluateJavaScript("S.mute = false; true")
            await second.save()
        }
    }

    func testGamesFromFoldersOpenWholeAndKeepTheirProgress() async throws {
        for game in Game.all where game.isFolder {
            func opened() async throws -> GamePage {
                let page = GamePage(game)
                try await waitUntil(game.id) {
                    let ready = "location.host == '\(game.id)' && document.readyState == 'complete' && document.fonts.size > 0 && [...document.images].every(i => !i.getAttribute('src') || i.naturalWidth > 0)"
                    return (try? await page.view.evaluateJavaScript(ready)) as? Bool == true
                }
                return page
            }
            let first = try await opened()
            _ = try await first.view.evaluateJavaScript("localStorage.setItem('hub-check', '1'); true")
            await first.save()
            try await Task.sleep(for: .seconds(1))
            let second = try await opened()
            let kept = try await second.view.evaluateJavaScript("localStorage.getItem('hub-check')") as? String
            XCTAssertEqual(kept, "1", game.id)
            let out = try await second.view.callAsyncJavaScript(
                "try { await fetch('https://example.com/', { mode: 'no-cors' }); return 'open' } catch { return 'closed' }",
                contentWorld: .page) as? String
            XCTAssertEqual(out, "closed", game.id)
            _ = try await second.view.evaluateJavaScript("localStorage.removeItem('hub-check'); true")
        }
    }

    func testInsecureSitesAreNotOpened() async throws {
        let browser = browser(.direct)
        let tab = try await visit(page("site", "/insecure"), browser)
        XCTAssertEqual(tab.problem, .noEncryption)
        let better = try await visit(URL(string: "http://example.com/")!, browser)
        XCTAssertNil(better.problem)
        XCTAssertEqual(better.url.scheme, "https")
        browser.closeAll()
    }

    func testDownloadsFinishCancelAndFail() async throws {
        let browser = browser(node)
        let tab = try await visit(page("hidden"), browser)
        let downloads = browser.downloads

        tab.open(page("hidden", "/file"))
        try await waitUntil("file") { downloads.items.first?.state == .done }
        let file = try XCTUnwrap(downloads.items.first?.file)
        XCTAssertEqual(try Data(contentsOf: file).count, 20 << 20)
        XCTAssertTrue(file.path().hasPrefix(folder.appending(path: "Downloads").path()))
        XCTAssertFalse(file.lastPathComponent.contains("/"))

        tab.open(page("hidden", "/slow"))
        try await waitUntil("slow start") { downloads.items.count == 2 }
        try await Task.sleep(for: .seconds(1))
        downloads.cancel(downloads.items[0])
        XCTAssertEqual(downloads.items[0].state, .cancelled)

        tab.open(page("hidden", "/cut"))
        try await waitUntil("cut") { downloads.items.count == 3 && downloads.items[0].state == .failed }
        let left = try FileManager.default.contentsOfDirectory(atPath: folder.appending(path: "Downloads").path())
        XCTAssertEqual(left.count, 1, "unfinished files must not stay")
        XCTAssertNil(tab.problem)
        browser.closeAll()
    }
}
