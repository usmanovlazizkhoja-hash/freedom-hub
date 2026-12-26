import XCTest
@testable import FreedomHub

@MainActor
final class CoreTests: XCTestCase {
    private var file: URL!

    override func setUp() async throws {
        file = URL.temporaryDirectory.appending(path: UUID().uuidString).appending(path: "library.json")
    }

    private func library() -> Library { Library(file: file) }
    private func browser(_ library: Library, _ route: Route = .blocked) -> Browser {
        Browser(library: library, downloads: Downloads(folder: file.deletingLastPathComponent()), route: route)
    }

    @MainActor
    func testFolders() {
        let library = Library(file: URL.temporaryDirectory.appending(path: UUID().uuidString))
        let folders = library.folders
        XCTAssertEqual(folders.first?.name, "Популярное")
        XCTAssertEqual(Set(folders.dropFirst().flatMap(\.services)), Set(library.catalog))
        XCTAssertTrue(folders.allSatisfy { $0.services.count >= 3 })
        _ = library.addOwn(name: "", url: URL(string: "https://example.com/")!)
        XCTAssertEqual(library.folders.last?.name, Service.ownCategory)
    }

    func testCatalogIsValid() {
        let services = Catalog.bundled().services
        XCTAssertGreaterThan(services.count, 10)
        XCTAssertEqual(Set(services.map(\.id)).count, services.count)
        XCTAssertEqual(Set(services.map(\.storeID) + [Service.web.storeID]).count, services.count + 1)
        for service in services {
            XCTAssertEqual(service.url.scheme, "https", service.id)
            XCTAssertTrue(service.owns(service.url), service.id)
            XCTAssertTrue(service.isKnown, service.id)
        }
    }

    func testAddresses() {
        XCTAssertEqual(Address.site(for: " example.com ")?.absoluteString, "https://example.com")
        XCTAssertEqual(Address.site(for: "http://example.com:80/a?b=1")?.absoluteString, "https://example.com/a?b=1")
        // A look-alike name with Cyrillic letters must be visible as such.
        XCTAssertEqual(Address.site(for: "https://\u{0430}pple.com").map(Address.displayHost), "xn--pple-43d.com")
        for bad in ["", "привет мир", "слово", "javascript:alert(1)", "file:///etc/passwd", "a@b.com", "site..com", ".com"] {
            XCTAssertNil(Address.site(for: bad), bad)
        }
        XCTAssertEqual(Address.page(for: "c++ & go")?.absoluteString, "https://duckduckgo.com/?q=c%2B%2B%20%26%20go")
    }

    func testServiceIsFoundByAddressWithoutFalseMatches() {
        let library = library()
        XCTAssertEqual(library.service(for: URL(string: "https://www.instagram.com/p/1")!).id, "instagram")
        XCTAssertEqual(library.service(for: URL(string: "https://notinstagram.com")!).id, "web")
        XCTAssertEqual(library.service(for: URL(string: "https://instagram.com.evil.org")!).id, "web")
    }

    func testLinkPolicy() {
        let tel = URL(string: "tel:123")!
        XCTAssertEqual(LinkPolicy.decide(tel, mainFrame: true, tapped: true), .askToLeave)
        XCTAssertEqual(LinkPolicy.decide(tel, mainFrame: true, tapped: false), .ignore)
        XCTAssertEqual(LinkPolicy.decide(URL(string: "file:///etc/passwd")!, mainFrame: true, tapped: true), .ignore)
        XCTAssertEqual(LinkPolicy.decide(URL(string: "https://a.com")!, mainFrame: true, tapped: false), .open)
        XCTAssertEqual(LinkPolicy.decide(URL(string: "http://a.com")!, mainFrame: true, tapped: false), .secure)
        XCTAssertEqual(LinkPolicy.decide(URL(string: "javascript:alert(1)")!, mainFrame: true, tapped: true), .ignore)
        for store in ["https://apps.apple.com/app/id835599320", "https://itunes.apple.com/us/app/id1", "https://play.google.com/store/apps/details?id=a"] {
            XCTAssertTrue(LinkPolicy.isStore(URL(string: store)), store)
        }
        for other in ["https://www.apple.com/", "https://play.google.com/books", "https://apps.apple.com.evil.org/"] {
            XCTAssertFalse(LinkPolicy.isStore(URL(string: other)), other)
        }
        XCTAssertTrue(LinkPolicy.isGoogleSignIn(URL(string: "https://accounts.google.com/v3/signin")))
    }

    func testLibraryIsSavedAndSearched() {
        let first = library()
        let instagram = first.service("instagram")!
        first.toggleFavorite(instagram)
        XCTAssertFalse(first.isFavorite(instagram))
        let own = first.addOwn(name: "", url: URL(string: "https://www.example.com")!)
        first.toggleFavorite(own)
        first.moveFavorite(own, by: -1)
        first.record(title: "A", url: URL(string: "https://example.com/1")!, service: own)
        first.flush()
        XCTAssertFalse(first.saveFailed)

        let second = library()
        XCTAssertEqual(second.favorites.map(\.id), ["facebook", "youtube", "tiktok", own.id, "telegram"])
        XCTAssertEqual(second.service(own.id)?.name, "example.com")
        XCTAssertEqual(second.history.count, 1)
        XCTAssertEqual(second.services.filter { $0.matches("ютуб") }.count, 0)
        XCTAssertEqual(second.services.filter { $0.matches("YOUT") }.map(\.id), ["youtube"])

        second.removeOwn(own)
        XCTAssertNil(second.service(own.id))
        XCTAssertTrue(second.history.isEmpty)
        XCTAssertFalse(second.favorites.contains { $0.id == own.id })
    }

    func testUpdateOffersTikTokOnce() throws {
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        // The file as version 0.2.0 and 0.3.0 wrote it.
        try Data(#"{"favorites":["instagram","facebook","youtube","telegram"],"own":[],"history":[],"tabs":[]}"#.utf8).write(to: file)
        let updated = library()
        XCTAssertEqual(updated.favorites.map(\.id), ["instagram", "facebook", "youtube", "tiktok", "telegram"])
        updated.toggleFavorite(updated.service("tiktok")!)
        XCTAssertFalse(library().favorites.contains { $0.id == "tiktok" })
    }

    func testHistoryJoinsRepeatsAndHasALimit() {
        let library = library()
        let url = URL(string: "https://example.com")!
        library.record(title: "A", url: url, service: .web)
        library.record(title: "B", url: url, service: .web)
        XCTAssertEqual(library.history.map(\.title), ["B"])
        library.record(title: "x", url: URL(string: "about:blank")!, service: .web)
        XCTAssertEqual(library.history.count, 1)
        for i in 0...Library.historyLimit {
            library.record(title: "", url: URL(string: "https://example.com/\(i)")!, service: .web)
        }
        XCTAssertEqual(library.history.count, Library.historyLimit)
    }

    func testDamagedLibraryIsKeptAside() throws {
        let folder = file.deletingLastPathComponent()
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try Data("oops".utf8).write(to: file)
        XCTAssertFalse(library().favorites.isEmpty)
        XCTAssertTrue(FileManager.default.fileExists(atPath: folder.appending(path: "library-damaged.json").path()))
    }

    func testTabLimitAndRestore() {
        let library = library()
        let browser = browser(library)
        for i in 0..<Browser.tabLimit { browser.open(URL(string: "https://example.com/\(i)")!) }
        XCTAssertFalse(browser.limitReached)
        browser.open(URL(string: "https://example.com/more")!)
        XCTAssertTrue(browser.limitReached)
        XCTAssertEqual(browser.tabs.count, Browser.tabLimit)
        browser.close(browser.tabs[0])
        library.flush()
        XCTAssertEqual(self.browser(self.library()).tabs.count, Browser.tabLimit - 1)
    }

    func testServiceReturnsToItsTab() {
        let library = library()
        let browser = browser(library)
        browser.open(library.service("instagram")!)
        browser.open(library.service("facebook")!)
        browser.open(library.service("instagram")!)
        XCTAssertEqual(browser.tabs.count, 2)
        XCTAssertEqual(browser.selected?.service.id, "instagram")
    }

    func testOnlyRecentTabsStayAwake() {
        let browser = browser(library(), .direct)
        for i in 0..<6 { browser.open(URL(string: "about:blank#\(i)")!) }
        XCTAssertEqual(browser.tabs.filter { $0.webView != nil }.count, Browser.awakeLimit)
        XCTAssertNotNil(browser.selected?.webView)
        browser.closeAll()
    }

    func testUnfinishedNodeSettingsBlockEverything() {
        XCTAssertEqual(Route.resolve(enabled: false, address: NodeAddress(), key: nil), .direct)
        XCTAssertEqual(Route.resolve(enabled: true, address: NodeAddress(), key: "k"), .blocked)
        let full = NodeAddress(host: "node.example.com", port: 443, user: "anna")
        XCTAssertEqual(Route.resolve(enabled: true, address: full, key: nil), .blocked)
        XCTAssertEqual(Route.resolve(enabled: true, address: full, key: "k"), .node(full, key: "k"))
        XCTAssertNil(Route.blocked.proxies)

        let browser = browser(library(), .blocked)
        browser.open(URL(string: "https://example.com")!)
        XCTAssertNil(browser.selected?.webView)
        XCTAssertEqual(browser.selected?.problem, .routeBlocked)
    }

    func testStoreIconsAreRead() {
        let answer = #"{"resultCount":2,"results":[{"trackId":7,"artworkUrl512":"https://a.example/7.jpg"},{"trackId":8,"artworkUrl512":"http://a.example/8.jpg"},{"kind":"other"}]}"#
        XCTAssertEqual(Icons.storeIcons(in: Data(answer.utf8)), [7: URL(string: "https://a.example/7.jpg")!])
        XCTAssertTrue(Icons.storeIcons(in: Data("<html>".utf8)).isEmpty)
    }

    func testIconsAreFoundInThePage() {
        let html = """
            <LINK rel="shortcut icon" href="/small.ico"><link rel='mask-icon' href='/mask.png'>
            <link sizes="192x192" href="//cdn.example/big.png?a=1&amp;b=2" rel="icon"><link rel=apple-touch-icon href=touch.png>
            <link rel="icon" type="image/svg+xml" href="/x.svg"><link rel="stylesheet" href="/icon.css"><link rel=icon href="http://a.b/c.png">
            """
        XCTAssertEqual(Icons.candidates(in: html, page: URL(string: "https://site.example/a/b")!).map(\.absoluteString), [
            "https://cdn.example/big.png?a=1&b=2", "https://site.example/a/touch.png", "https://site.example/small.ico",
            "https://site.example/apple-touch-icon.png", "https://site.example/favicon.ico"])
    }

    func testInsecurePagesAreNotAllowed() {
        XCTAssertNil(Bundle.main.object(forInfoDictionaryKey: "NSAppTransportSecurity"))
    }

    func testDownloadCutByClosingTheAppIsNotShownAsDone() throws {
        let folder = file.deletingLastPathComponent().appending(path: "Downloads")
        let cut = folder.appending(path: "1/.unfinished"), done = folder.appending(path: "2")
        for (place, name) in [(cut, "half.pdf"), (done, "whole.pdf")] {
            try FileManager.default.createDirectory(at: place, withIntermediateDirectories: true)
            try Data("x".utf8).write(to: place.appending(path: name))
        }
        let downloads = Downloads(folder: folder)
        XCTAssertEqual(downloads.items.map(\.name), ["whole.pdf"])
        XCTAssertFalse(FileManager.default.fileExists(atPath: folder.appending(path: "1").path()))
        downloads.remove(downloads.items[0])
        XCTAssertFalse(FileManager.default.fileExists(atPath: done.path()))
    }

    func testDownloadNamesAreSafe() {
        XCTAssertEqual(Downloads.safeName("../../a.pdf"), "_.._a.pdf")
        XCTAssertEqual(Downloads.safeName(".."), "Файл")
        XCTAssertEqual(Downloads.safeName("отчёт.pdf"), "отчёт.pdf")
        XCTAssertTrue(Downloads.safeName(String(repeating: "a", count: 300) + ".pdf").hasSuffix(".pdf"))
    }

    func testServerCode() throws {
        let code = try XCTUnwrap(ServerCode(" freedomhub://server?host=5.75.200.10&port=443&user=me&key=a-b_c\n"))
        XCTAssertEqual(code.address, NodeAddress(host: "5.75.200.10", port: 443, user: "me", encrypted: true))
        XCTAssertEqual(code.key, "a-b_c")
        for bad in ["", "hello", "https://server?host=1.1.1.1&port=443&user=me&key=k",
                    "freedomhub://server?host=1.1.1.1&port=443&user=me", "freedomhub://server?host=&port=443&user=me&key=k",
                    "freedomhub://server?host=1.1.1.1/x&port=443&user=me&key=k", "freedomhub://server?host=1.1.1.1&port=0&user=me&key=k",
                    "freedomhub://other?host=1.1.1.1&port=443&user=me&key=k"] {
            XCTAssertNil(ServerCode(bad), bad)
        }
    }
}
