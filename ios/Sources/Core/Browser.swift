import Foundation
import Observation
import WebKit

/// All open tabs.
@MainActor
@Observable
final class Browser {
    static let tabLimit = 8
    /// Only the most recent tabs stay loaded, so that the phone does not run out of memory.
    static let awakeLimit = 4

    private(set) var tabs: [Tab] = []
    private(set) var selected: Tab?
    /// The browser covers the rest of the app while this is true.
    var isOpen = false
    var limitReached = false

    let library: Library
    let downloads: Downloads
    let stores: BrowserStores
    let icons: Icons
    let usesNode: Bool

    init(library: Library, downloads: Downloads, route: Route, icons: Icons? = nil) {
        self.library = library
        self.downloads = downloads
        stores = BrowserStores(route: route)
        usesNode = route != .direct
        self.icons = icons ?? Icons(route: route)
        tabs = library.savedTabs.prefix(Self.tabLimit).compactMap { saved in
            library.service(saved.serviceID).map { Tab(service: $0, url: saved.url, browser: self) }
        }
    }

    /// Returns to the service's tab if there is one, otherwise opens a new one.
    func open(_ service: Service) {
        if let tab = tabs.filter({ $0.service.id == service.id }).max(by: { $0.lastUsed < $1.lastUsed }) {
            select(tab)
        } else {
            open(service.url, in: service)
        }
    }

    func open(_ url: URL, in service: Service? = nil) {
        guard tabs.count < Self.tabLimit else { limitReached = true; return }
        let tab = Tab(service: service ?? library.service(for: url), url: url, browser: self)
        tabs.append(tab)
        select(tab)
    }

    /// An address typed while a tab is open stays in it, unless it belongs to another service.
    func go(to url: URL, from tab: Tab) {
        if library.service(for: url).id == tab.service.id { tab.open(url) } else { open(url) }
    }

    func select(_ tab: Tab) {
        tab.lastUsed = .now
        selected = tab
        isOpen = true
        tab.start()
        rest()
        tabsChanged()
    }

    func close(_ tab: Tab) {
        tab.sleep()
        tabs.removeAll { $0.id == tab.id }
        if selected?.id == tab.id {
            selected = nil
            // A closed sign-in window gives way to the page that opened it.
            if isOpen, let opener = tab.opener, tabs.contains(where: { $0.id == opener.id }) {
                select(opener)
            } else {
                isOpen = false
            }
        }
        tabsChanged()
    }

    func closeAll() {
        tabs.forEach { $0.sleep() }
        tabs = []
        selected = nil
        isOpen = false
        tabsChanged()
    }

    func openPopup(from parent: Tab, url: URL, configuration: WKWebViewConfiguration) -> WKWebView? {
        guard tabs.count < Self.tabLimit else { return nil }
        let tab = Tab(service: parent.service, url: url.host() == nil ? parent.url : url, browser: self)
        tab.opener = parent
        guard let view = tab.wake(popup: configuration) else { return nil }
        tabs.append(tab)
        select(tab)
        return view
    }

    /// Signs out of one service: closes its tabs first, so that they cannot write the data back.
    func clear(_ service: Service) async {
        tabs.filter { $0.service.id == service.id }.forEach(close)
        await stores.clear(service)
    }

    func clearEverything() async {
        closeAll()
        for service in library.services + [.web] { await stores.clear(service) }
        library.clearHistory()
    }

    func remove(_ service: Service) async {
        await clear(service)
        icons.forget(service)
        library.removeOwn(service)
    }

    func freeMemory() {
        tabs.filter { $0.id != selected?.id }.forEach { $0.sleep() }
    }

    func tabsChanged() {
        library.saveTabs(tabs.map { SavedTab(serviceID: $0.service.id, url: $0.url) })
    }

    private func rest() {
        tabs.filter { $0.webView != nil && $0.id != selected?.id }
            .sorted { $0.lastUsed > $1.lastUsed }
            .dropFirst(Self.awakeLimit - 1)
            .forEach { $0.sleep() }
    }
}
