import Foundation
import Network
import Security

/// Address of a Freedom Hub node. The key is kept separately, in the Keychain.
struct NodeAddress: Codable, Equatable {
    var host = ""
    var port = 8443
    var user = ""
    /// Off only for a test node at home: without it the key and site names travel in the open.
    var encrypted = true

    var isComplete: Bool {
        !host.isEmpty && !user.isEmpty && (1...65535).contains(port)
            && host.rangeOfCharacter(from: CharacterSet(charactersIn: "/: ").union(.whitespacesAndNewlines)) == nil
    }
}

/// Everything needed to connect a server, in one line of text: `freedomhub://server?host=…&port=…&user=…&key=…`.
/// The page in `server/` makes it, also as a picture for the camera.
struct ServerCode: Equatable, Identifiable {
    var address: NodeAddress
    var key: String
    var id: String { address.host }

    init?(_ text: String) {
        guard let parts = URLComponents(string: text.trimmingCharacters(in: .whitespacesAndNewlines)),
              parts.scheme?.lowercased() == "freedomhub", parts.host == "server" else { return nil }
        func value(_ name: String) -> String { parts.queryItems?.first { $0.name == name }?.value ?? "" }
        // A code always means an encrypted connection: a stranger's link must not switch it off.
        address = NodeAddress(host: value("host"), port: Int(value("port")) ?? 0, user: value("user"))
        key = value("key")
        guard address.isComplete, !key.isEmpty else { return nil }
    }
}

/// How the browser reaches the internet. It is chosen once, when the app starts: WebKit keeps
/// connections that are already open on their old route (WebKit bug 316948).
enum Route: Equatable {
    case direct
    case node(NodeAddress, key: String)
    /// A node is switched on but cannot be used. Nothing may be opened, least of all directly.
    case blocked

    static func resolve(enabled: Bool, address: NodeAddress, key: String?) -> Route {
        guard enabled else { return .direct }
        guard address.isComplete, let key, !key.isEmpty else { return .blocked }
        return .node(address, key: key)
    }

    /// `nil` means that no page may be loaded.
    var proxies: [ProxyConfiguration]? {
        switch self {
        case .direct:
            return []
        case .blocked:
            return nil
        case let .node(address, key):
            guard let port = NWEndpoint.Port(rawValue: UInt16(clamping: address.port)) else { return nil }
            var proxy = ProxyConfiguration(
                httpCONNECTProxy: .hostPort(host: NWEndpoint.Host(address.host), port: port),
                tlsOptions: address.encrypted ? NWProtocolTLS.Options() : nil)
            proxy.applyCredential(username: address.user, password: key)
            proxy.allowFailover = false
            return [proxy]
        }
    }
}

extension Route {
    /// Video calls send packets around any proxy and show the real address to the other side,
    /// so with a node they are switched off. Pages see a browser without calls.
    static let callsOff = """
        (() => {
            const names = ["RTCPeerConnection", "webkitRTCPeerConnection", "RTCDataChannel", "WebTransport"]
            const done = new WeakSet()
            // An empty frame inside a page gets no script of its own, so its parent cleans it before anyone can use it.
            const clean = (view) => {
                try {
                    if (!view || done.has(view.document)) return
                    done.add(view.document)
                } catch { return } // a frame of another site has run this script itself
                for (const name of names) {
                    try { Object.defineProperty(view, name, { value: undefined, writable: false, configurable: false }) } catch {}
                }
                const sweep = () => { for (let i = 0; i < view.length; i++) clean(view[i]) }
                const wrap = (owner, name, kind, after) => {
                    const about = owner && Object.getOwnPropertyDescriptor(owner, name)
                    if (!about || !about[kind]) return
                    about[kind] = new Proxy(about[kind], { apply: (target, self, values) => after(Reflect.apply(target, self, values)) })
                    Object.defineProperty(owner, name, about)
                }
                const swept = (answer) => { sweep(); return answer }
                const window = (answer) => { clean(answer); return answer }
                const page = (answer) => { clean(answer && answer.defaultView); return answer }
                for (const name of ["appendChild", "insertBefore", "replaceChild"]) wrap(view.Node.prototype, name, "value", swept)
                for (const type of [view.Element, view.Document, view.DocumentFragment, view.CharacterData])
                    for (const name of ["append", "prepend", "before", "after", "replaceWith", "replaceChildren", "moveBefore",
                        "insertAdjacentElement", "insertAdjacentHTML", "setHTML", "setHTMLUnsafe", "write", "writeln"]) wrap(type.prototype, name, "value", swept)
                for (const type of [view.Element, view.ShadowRoot])
                    for (const name of ["innerHTML", "outerHTML"]) wrap(type.prototype, name, "set", swept)
                wrap(view.Range.prototype, "insertNode", "value", swept)
                wrap(view.Range.prototype, "surroundContents", "value", swept)
                wrap(view.Document.prototype, "execCommand", "value", swept)
                for (const type of [view.HTMLIFrameElement, view.HTMLFrameElement, view.HTMLObjectElement]) {
                    wrap(type.prototype, "contentWindow", "get", window)
                    wrap(type.prototype, "contentDocument", "get", page)
                }
                wrap(view.HTMLIFrameElement.prototype, "getSVGDocument", "value", page)
                wrap(view, "open", "value", window)
                new view.MutationObserver(sweep).observe(view.document, { childList: true, subtree: true })
                sweep()
            }
            clean(window)
        })()
        """
}

enum Keychain {
    private static let query: [String: Any] = [
        kSecClass as String: kSecClassGenericPassword,
        kSecAttrService as String: "freedomhub.node",
        kSecAttrAccount as String: "key",
    ]

    static func read() -> String? {
        var item: CFTypeRef?
        let request = query.merging([kSecReturnData as String: true]) { $1 }
        guard SecItemCopyMatching(request as CFDictionary, &item) == errSecSuccess,
              let data = item as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    /// An empty key removes the saved one. Returns false if the phone refused.
    static func write(_ key: String) -> Bool {
        let removed = SecItemDelete(query as CFDictionary)
        guard removed == errSecSuccess || removed == errSecItemNotFound else { return false }
        guard !key.isEmpty else { return true }
        let item = query.merging([
            kSecValueData as String: Data(key.utf8),
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
        ]) { $1 }
        return SecItemAdd(item as CFDictionary, nil) == errSecSuccess
    }
}
