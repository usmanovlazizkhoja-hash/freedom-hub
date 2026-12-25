import Foundation
import Observation

struct Visit: Codable, Identifiable, Equatable {
    var id = UUID()
    var title: String
    var url: URL
    var serviceID: String
    var date: Date
}

struct Folder: Identifiable, Equatable {
    let name: String
    let services: [Service]
    var id: String { name }
}

struct SavedTab: Codable, Equatable {
    var serviceID: String
    var url: URL
}

/// Everything the app remembers by itself: favourites, own sites, history and open tabs.
/// It stays in one protected file on the phone.
@MainActor
@Observable
final class Library {
    static let historyLimit = 1000

    private struct Content: Codable {
        var favorites: [String] = ["instagram", "facebook", "youtube", "tiktok", "telegram"]
        var own: [Service] = []
        var history: [Visit] = []
        var tabs: [SavedTab] = []
        /// Favourites that a new version has already offered. Absent in files of 0.3.0 and older.
        var offered: [String]? = Library.newFavorites
    }

    /// Put among the favourites once after an update. Whoever removes them does not get them back.
    private static let newFavorites = ["tiktok"]

    let catalog: [Service]
    private var content = Content()
    private let file: URL
    /// Set when the last save failed, so that the person is not left thinking it worked.
    private(set) var saveFailed = false
    @ObservationIgnored private var waiting: Task<Void, Never>?

    init(catalog: [Service] = Catalog.bundled().services, file: URL? = nil) {
        self.catalog = catalog
        self.file = file ?? URL.applicationSupportDirectory.appending(path: "library.json")
        guard let data = try? Data(contentsOf: self.file) else { return }
        if let saved = try? JSONDecoder().decode(Content.self, from: data) {
            content = saved
            offerNewFavorites()
        } else {
            // Keep the unreadable file instead of overwriting it with the next save.
            let copy = self.file.deletingLastPathComponent().appending(path: "library-damaged.json")
            try? FileManager.default.removeItem(at: copy)
            try? FileManager.default.moveItem(at: self.file, to: copy)
        }
    }

    private func offerNewFavorites() {
        let offered = content.offered ?? []
        let new = Self.newFavorites.filter { !offered.contains($0) }
        guard !new.isEmpty else { return }
        content.favorites.insert(contentsOf: new.filter { !content.favorites.contains($0) }, at: min(3, content.favorites.count))
        content.offered = offered + new
        save()
    }

    var services: [Service] { content.own + catalog }
    var history: [Visit] { content.history }
    var savedTabs: [SavedTab] { content.tabs }
    var favorites: [Service] { content.favorites.compactMap(service) }

    /// The popular services first, then a folder for every category, and the person's own sites at the end.
    var folders: [Folder] {
        let categories = (catalog + content.own).map(\.category).reduce(into: [String]()) { if !$0.contains($1) { $0.append($1) } }
        return [Folder(name: "Популярное", services: catalog.filter { $0.popular == true })]
            + categories.map { name in Folder(name: name, services: services.filter { $0.category == name }) }
    }

    func service(_ id: String) -> Service? {
        id == Service.web.id ? .web : services.first { $0.id == id }
    }

    /// The service whose sign-in should be used for an address typed by hand.
    func service(for url: URL) -> Service {
        services.first { $0.owns(url) } ?? .web
    }

    func isFavorite(_ service: Service) -> Bool { content.favorites.contains(service.id) }

    func toggleFavorite(_ service: Service) {
        if let index = content.favorites.firstIndex(of: service.id) {
            content.favorites.remove(at: index)
        } else {
            content.favorites.append(service.id)
        }
        save()
    }

    func moveFavorite(_ service: Service, by step: Int) {
        // Work on visible favourites, so that a hidden leftover id cannot swallow a move.
        var ids = favorites.map(\.id)
        guard let from = ids.firstIndex(of: service.id), ids.indices.contains(from + step) else { return }
        ids.swapAt(from, from + step)
        content.favorites = ids
        save()
    }

    func addOwn(name: String, url: URL) -> Service {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let service = Service.own(name: trimmed.isEmpty ? Address.displayHost(url) : trimmed, url: url)
        content.own.append(service)
        save()
        return service
    }

    func removeOwn(_ service: Service) {
        content.own.removeAll { $0.id == service.id }
        content.favorites.removeAll { $0 == service.id }
        content.history.removeAll { $0.serviceID == service.id }
        save()
    }

    func record(title: String, url: URL, service: Service, date: Date = .now) {
        guard url.scheme == "https" || url.scheme == "http" else { return }
        let title = title.isEmpty ? Address.displayHost(url) : title
        if let last = content.history.first, last.url == url, last.serviceID == service.id {
            content.history[0].title = title
            content.history[0].date = date
        } else {
            content.history.insert(Visit(title: title, url: url, serviceID: service.id, date: date), at: 0)
            if content.history.count > Self.historyLimit { content.history.removeLast() }
        }
        saveSoon()
    }

    func removeVisits(_ ids: Set<UUID>) {
        content.history.removeAll { ids.contains($0.id) }
        save()
    }

    func clearHistory() {
        content.history = []
        save()
    }

    func saveTabs(_ tabs: [SavedTab]) {
        guard tabs != content.tabs else { return }
        content.tabs = tabs
        saveSoon()
    }

    /// Pages may change their address several times a second, so such changes are written together.
    private func saveSoon() {
        guard waiting == nil else { return }
        waiting = Task { [weak self] in
            try? await Task.sleep(for: .seconds(1))
            guard !Task.isCancelled else { return }
            self?.flush()
        }
    }

    /// Writes what is still waiting, for example before the app leaves the screen.
    func flush() { if waiting != nil { save() } }

    private func save() {
        waiting?.cancel()
        waiting = nil
        do {
            try FileManager.default.createDirectory(
                at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
            try JSONEncoder().encode(content)
                .write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            var file = file
            var values = URLResourceValues()
            values.isExcludedFromBackup = true
            try? file.setResourceValues(values)
            saveFailed = false
        } catch {
            saveFailed = true
        }
    }
}
