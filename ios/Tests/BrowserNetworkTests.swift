import WebKit
import XCTest
@testable import FreedomHub

/// Real pages in the real browser engine. The node tests need a node started beside the simulator:
/// see .github/workflows/ios.yml for HUB_NODE_* values.
@MainActor
final class BrowserNetworkTests: XCTestCase {
    private let env = ProcessInfo.processInfo.environment
    private var folder: URL!

    override func setUp() async throws {
        folder = URL.temporaryDirectory.appending(path: UUID().uuidString)
    }

    private func browser(_ route: Route) -> Browser {
        Browser(library: Library(file: folder.appending(path: "library.json")),
                downloads: Downloads(folder: folder.appending(path: "Downloads")), route: route)
    }

    private func service(_ url: String) -> Service { .own(name: "test", url: URL(string: url)!) }

    private func settle(_ tab: Tab, seconds: Double = 40) async throws {
        let end = Date.now.addingTimeInterval(seconds)
        while Date.now < end {
            if tab.problem != nil || (!tab.isLoading && !tab.title.isEmpty) { return }
            try await Task.sleep(for: .milliseconds(200))
        }
    }

    private func node(port: String, encrypted: Bool, key: String? = nil) throws -> Route {
        guard let port = env[port].flatMap(Int.init), let user = env["HUB_NODE_USER"],
              let saved = env["HUB_NODE_KEY"] else { throw XCTSkip("no test node") }
        return .node(NodeAddress(host: "localhost", port: port, user: user, encrypted: encrypted), key: key ?? saved)
    }

    private func opens(_ route: Route, _ url: String) async throws -> Tab {
        let browser = browser(route)
        browser.open(service(url))
        let tab = try XCTUnwrap(browser.selected)
        try await settle(tab)
        withExtendedLifetime(browser) {}
        return tab
    }

    func testPageOpensDirectly() async throws {
        let tab = try await opens(.direct, "https://example.com/")
        XCTAssertNil(tab.problem)
        XCTAssertEqual(tab.title, "Example Domain")
        XCTAssertTrue(tab.isSecure)
    }

    func testPageOpensThroughNode() async throws {
        let tab = try await opens(node(port: "HUB_NODE_PORT", encrypted: false), "https://example.org/")
        XCTAssertNil(tab.problem)
        XCTAssertEqual(tab.title, "Example Domain")
    }

    func testPageOpensThroughEncryptedNode() async throws {
        let tab = try await opens(node(port: "HUB_NODE_TLS_PORT", encrypted: true), "https://example.net/")
        XCTAssertNil(tab.problem)
        XCTAssertEqual(tab.title, "Example Domain")
    }

    /// A person's own server has no name, only an address, and its certificate is for that address.
    func testPageOpensThroughServerWithoutName() async throws {
        guard let port = env["HUB_NODE_TLS_PORT"], let user = env["HUB_NODE_USER"],
              let key = env["HUB_NODE_KEY"] else { throw XCTSkip("no test node") }
        let code = try XCTUnwrap(ServerCode("freedomhub://server?host=127.0.0.1&port=\(port)&user=\(user)&key=\(key)"))
        let tab = try await opens(.node(code.address, key: code.key), "https://example.net/")
        XCTAssertNil(tab.problem)
        XCTAssertEqual(tab.title, "Example Domain")
        let connection = Connection(defaults: UserDefaults(suiteName: UUID().uuidString)!, key: nil)
        var wrong = code
        wrong.key = "wrong"
        let connected = await connection.connect(wrong)
        XCTAssertEqual(connected, .silent)
        XCTAssertFalse(connection.enabled, "a server that does not let us in must not be switched on")
    }

    func testWrongKeyOpensNothing() async throws {
        let tab = try await opens(node(port: "HUB_NODE_PORT", encrypted: false, key: "wrong"), "https://example.com/")
        XCTAssertNotEqual(tab.title, "Example Domain")
        XCTAssertNotNil(tab.problem)
    }

    func testDeadNodeNeverFallsBackToDirect() async throws {
        let dead = Route.node(NodeAddress(host: "localhost", port: 9, user: "a", encrypted: false), key: "k")
        let tab = try await opens(dead, "https://example.com/")
        XCTAssertNotEqual(tab.title, "Example Domain")
        XCTAssertEqual(tab.problem, .nodeUnavailable)
    }

    func testEachServiceHasItsOwnSignIn() async throws {
        let browser = browser(.direct)
        let one = service("https://one.example"), two = service("https://two.example")
        let cookie = try XCTUnwrap(HTTPCookie(properties: [
            .domain: "example.com", .path: "/", .name: "session", .value: "secret",
            .expires: Date.now.addingTimeInterval(3600),
        ]))
        let first = try XCTUnwrap(browser.stores.store(one)), second = try XCTUnwrap(browser.stores.store(two))
        await first.httpCookieStore.setCookie(cookie)
        await second.httpCookieStore.setCookie(cookie)
        await browser.clear(one)
        let left = await first.httpCookieStore.allCookies(), kept = await second.httpCookieStore.allCookies()
        XCTAssertTrue(left.isEmpty)
        XCTAssertEqual(kept.map(\.value), ["secret"])
        await browser.clear(two)
    }
}
