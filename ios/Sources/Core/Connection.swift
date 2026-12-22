import Foundation
import Network
import Observation

/// Shows internet and node separately and holds the node settings.
@MainActor
@Observable
final class Connection {
    enum Answer { case connected, silent, notSaved }
    enum NodeState: Equatable { case unknown, checking, works, failed }

    /// The route in use since the app started.
    let route: Route
    private(set) var isOnline = true
    private(set) var nodeState = NodeState.unknown
    private(set) var enabled: Bool
    private(set) var address: NodeAddress
    private(set) var key: String

    /// A server from a link or a pasted code. Nothing changes until the person agrees.
    var offered: ServerCode?

    private let defaults: UserDefaults
    private let monitor = NWPathMonitor()

    init(defaults: UserDefaults = .standard, key: String? = Keychain.read()) {
        self.defaults = defaults
        let enabled = defaults.bool(forKey: "node.enabled")
        let address = defaults.data(forKey: "node.address")
            .flatMap { try? JSONDecoder().decode(NodeAddress.self, from: $0) } ?? NodeAddress()
        self.enabled = enabled
        self.address = address
        self.key = key ?? ""
        route = Route.resolve(enabled: enabled, address: address, key: key)
        monitor.pathUpdateHandler = { [weak self] path in
            let online = path.status == .satisfied
            Task { @MainActor in self?.isOnline = online }
        }
        monitor.start(queue: .main)
    }

    deinit { monitor.cancel() }

    var needsRestart: Bool {
        Route.resolve(enabled: enabled, address: address, key: key) != route
    }

    func save(enabled: Bool, address: NodeAddress, key: String) -> Bool {
        guard Keychain.write(key), let data = try? JSONEncoder().encode(address) else { return false }
        defaults.set(enabled, forKey: "node.enabled")
        defaults.set(data, forKey: "node.address")
        self.enabled = enabled
        self.address = address
        self.key = key
        return true
    }

    /// Switches the server on, but only one that answers: otherwise every site would stop opening.
    func connect(_ code: ServerCode) async -> Answer {
        guard await Self.reaches(through: .node(code.address, key: code.key)) else { return .silent }
        return save(enabled: true, address: code.address, key: code.key) ? .connected : .notSaved
    }

    func check() async {
        guard case .node = route else { return }
        nodeState = .checking
        nodeState = await Self.reaches(through: route) ? .works : .failed
    }

    /// Opens Apple's small test page through a route.
    nonisolated static func reaches(through route: Route) async -> Bool {
        guard let proxies = route.proxies else { return false }
        let configuration = URLSessionConfiguration.ephemeral
        configuration.proxyConfigurations = proxies
        configuration.timeoutIntervalForRequest = 10
        let session = URLSession(configuration: configuration)
        defer { session.finishTasksAndInvalidate() }
        let url = URL(string: "https://www.apple.com/library/test/success.html")!
        guard let (_, response) = try? await session.data(from: url) else { return false }
        return (response as? HTTPURLResponse)?.statusCode == 200
    }
}
