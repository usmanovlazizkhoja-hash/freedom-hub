import Foundation
import WebKit

/// One separate, permanent browser store for each service.
@MainActor
final class BrowserStores {
    private let route: Route
    private var stores: [UUID: WKWebsiteDataStore] = [:]

    init(route: Route) { self.route = route }

    /// `nil` when the route is blocked. The proxy is set before the first page uses the store.
    func store(_ service: Service) -> WKWebsiteDataStore? {
        if let store = stores[service.storeID] { return store }
        guard let proxies = route.proxies else { return nil }
        let store = WKWebsiteDataStore(forIdentifier: service.storeID)
        store.proxyConfigurations = proxies
        stores[service.storeID] = store
        return store
    }

    /// Signs out of one service and forgets everything its site saved.
    func clear(_ service: Service) async {
        let store = stores[service.storeID] ?? WKWebsiteDataStore(forIdentifier: service.storeID)
        await store.removeData(ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(), modifiedSince: .distantPast)
    }
}
