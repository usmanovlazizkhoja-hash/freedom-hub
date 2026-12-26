import WebKit
import XCTest
@testable import FreedomHub

/// Opens every site of the catalogue as a phone and as a computer, takes a picture and writes down who asks for
/// an app. It is a survey and not a check: sites change and treat a data centre differently. Run by hand only.
@MainActor
final class CatalogueTests: XCTestCase {
    private let screens = ProcessInfo.processInfo.environment["HUB_SCREENS"]

    override func setUp() async throws {
        try XCTSkipIf(ProcessInfo.processInfo.environment["HUB_SURVEY"] != "yes", "only by hand")
    }

    private static let look = """
        const seen = (e) => { const r = e.getBoundingClientRect(); return r.width > 20 && r.height > 8 && r.bottom > 0 && r.top < innerHeight }
        const asks = [...document.querySelectorAll('a, button, [role=button], [role=dialog]')].filter((e) => {
            const link = e.href || '', text = e.innerText || ''
            return seen(e) && (/apps\\.apple\\.com|itunes\\.apple|onelink|app\\.link|smart\\.link|^itms/.test(link) ||
                (text.length < 200 && /\\b(open|get|use|install|download|continue|switch)\\b.{0,20}\\bapp\\b|^install$|^get app$|app store/i.test(text)))
        }).map((e) => (e.innerText || e.getAttribute('aria-label') || 'picture').trim().replace(/\\s+/g, ' ').slice(0, 60))
        return JSON.stringify({title: document.title.slice(0, 60), url: location.href.slice(0, 120), width: document.documentElement.scrollWidth,
            asks: [...new Set(asks)].slice(0, 6), text: (document.body?.innerText || '').trim().replace(/\\s+/g, ' ').slice(0, 160)})
        """

    private static let media = """
        const old = window.WebKitMediaKeys, kinds = ['com.apple.fps', 'com.apple.fps.1_0', 'com.apple.fps.2_0', 'com.apple.fps.3_0']
        const modern = []
        if (navigator.requestMediaKeySystemAccess) for (const kind of kinds) {
            try {
                await navigator.requestMediaKeySystemAccess(kind, [{initDataTypes: ['sinf', 'skd', 'cenc'],
                    audioCapabilities: [{contentType: 'audio/mp4; codecs="mp4a.40.2"'}]}])
                modern.push(kind)
            } catch (error) { modern.push(kind + ' ' + error.name) }
        }
        return JSON.stringify({agent: navigator.userAgent, touch: navigator.maxTouchPoints, platform: navigator.platform,
            request: typeof navigator.requestMediaKeySystemAccess, modern, old: typeof old,
            oldKinds: old ? kinds.filter((x) => old.isTypeSupported(x, 'audio/mp4')) : [],
            source: typeof window.MediaSource, managed: typeof window.ManagedMediaSource})
        """

    private func browser() -> Browser {
        let folder = URL.temporaryDirectory.appending(path: UUID().uuidString)
        return Browser(library: Library(file: folder.appending(path: "library.json")),
                       downloads: Downloads(folder: folder.appending(path: "Downloads")), route: .direct)
    }

    private func ask(_ code: String, _ tab: Tab) async -> String {
        guard let view = tab.webView else { return "no page" }
        return (try? await view.callAsyncJavaScript(code, contentWorld: .page) as? String) ?? "no answer"
    }

    private func picture(_ name: String, _ tab: Tab) async {
        guard let screens, let view = tab.webView,
              let image = try? await view.takeSnapshot(configuration: nil) else { return }
        try? image.jpegData(compressionQuality: 0.6)?.write(to: URL(filePath: screens).appending(path: "site-\(name).jpg"))
    }

    private func survey(_ pages: [(name: String, url: URL, desktop: Bool)], _ also: (Tab, String) async -> Void = { _, _ in }) async throws {
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.isHidden = false
        for start in stride(from: 0, to: pages.count, by: Browser.awakeLimit) {
            let browser = browser(), part = pages[start..<min(start + Browser.awakeLimit, pages.count)]
            var tabs: [(String, Tab)] = []
            for page in part {
                var service = Service.own(name: page.name, url: page.url)
                service.desktop = page.desktop
                browser.open(page.url, in: service)
                let tab = try XCTUnwrap(browser.selected)
                tab.webView?.frame = window.bounds
                tab.webView.map(window.addSubview)
                tabs.append((page.name + (page.desktop ? "-computer" : "-phone"), tab))
            }
            try await Task.sleep(for: .seconds(22))
            for (name, tab) in tabs {
                tab.webView.map(window.bringSubviewToFront)
                try await Task.sleep(for: .seconds(1))
                print("HUB site \(name): \(tab.problem.map { "problem \($0) " } ?? "")\(await ask(Self.look, tab))")
                await picture(name, tab)
                await also(tab, name)
            }
            tabs.forEach { $0.1.webView?.removeFromSuperview() }
            browser.closeAll()
        }
    }

    func testEverySite() async throws {
        try await survey(Catalog.bundled().services.flatMap { [($0.id, $0.url, false), ($0.id, $0.url, true)] })
    }

    /// TikTok covers its page with a card that leads to the App Store. What is under the card, and where does it lead?
    func testTikTok() async throws {
        let home = URL(string: "https://www.tiktok.com/")!
        let card = """
            const x = [...document.querySelectorAll('*')].find((e) => e.children.length === 0 && /full app experience/i.test(e.textContent))
            let box = x; while (box && box.parentElement && box.parentElement !== document.body) box = box.parentElement
            return box ? box.outerHTML.replace(/ d="[^"]*"/g, '').slice(0, 3500) : 'no card'
            """
        func press(_ words: String) -> String { """
            const all = [...document.querySelectorAll('a, button, div, span')].filter((e) => \(words) && e.getBoundingClientRect().width > 0)
            const one = all[all.length - 1]
            one?.click()
            await new Promise((done) => setTimeout(done, 7000))
            return one ? one.outerHTML.replace(/ d="[^"]*"/g, '').slice(0, 300) : 'nothing to press'
            """ }
        try await survey([("tt", home, false), ("tt", home, true)]) { tab, name in
            print("HUB card \(name): \(await ask(card, tab))")
            print("HUB open \(name): \(await ask(press("/^open tiktok$/i.test(e.innerText || '')"), tab))")
            print("HUB after open \(name): \(tab.leaving?.absoluteString ?? "-") \(await ask(Self.look, tab))")
            await picture(name + "-open", tab)
            print("HUB close \(name): \(await ask(press("/close/i.test((e.className || '') + (e.getAttribute('aria-label') || '') + (e.dataset.e2e || ''))"), tab))")
            print("HUB after close \(name): \(await ask(Self.look, tab)) videos \(await ask("return JSON.stringify([...document.querySelectorAll('video')].map((v) => [v.paused, v.currentTime, v.videoWidth]))", tab))")
            await picture(name + "-closed", tab)
            print("HUB scroll \(name): " + (await ask("""
                scrollBy(0, innerHeight); document.querySelectorAll('*').forEach((e) => { if (e.scrollHeight > e.clientHeight + 200) e.scrollBy(0, innerHeight) })
                await new Promise((done) => setTimeout(done, 6000)); return location.href
                """, tab)))
            await picture(name + "-next", tab)
        }
    }

    /// What happens when a person presses "play" in Spotify, and what this window can do with protected music.
    func testSpotify() async throws {
        let song = URL(string: "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT")!
        try await survey([("song", song, false), ("song", song, true)]) { tab, name in
            print("HUB media \(name): \(await ask(Self.media, tab))")
            print("HUB play \(name): " + (await ask("""
                const button = document.querySelector('[data-testid=play-button], button[aria-label^=Play], [data-testid*=play]')
                button?.click()
                await new Promise((done) => setTimeout(done, 6000))
                return button ? button.outerHTML.slice(0, 200) : 'no button'
                """, tab)))
            print("HUB after \(name): \(tab.leaving?.absoluteString ?? "") \(await ask(Self.look, tab))")
            await picture(name + "-play", tab)
        }
    }
}
