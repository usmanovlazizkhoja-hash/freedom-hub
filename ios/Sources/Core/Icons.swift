import Observation
import UIKit
import WebKit

/// The sites' own icons, taken from the sites themselves like in any browser. They are not part of the app.
/// A site that does not open gives no icon: then it is taken from the page of its app in the App Store.
/// While there is no icon at all, the tile shows a letter.
@MainActor
@Observable
final class Icons {
    private(set) var images: [String: UIImage] = [:]
    private let folder: URL
    private let route: Route
    @ObservationIgnored private var asked: Set<String> = []
    private static let freshFor: TimeInterval = 30 * 24 * 3600

    init(route: Route, folder: URL = URL.cachesDirectory.appending(path: "Icons", directoryHint: .isDirectory)) {
        self.route = route
        self.folder = folder
        for file in (try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? [] {
            images[file.deletingPathExtension().lastPathComponent] = UIImage(contentsOfFile: file.path(percentEncoded: false))
        }
    }

    /// Asks each site for its icon, once a month. The request carries no sign-in and goes the same way as the pages.
    func refresh(_ services: [Service]) async {
        guard let proxies = route.proxies else { return }
        let wanted = services.filter { !isFresh($0) && asked.insert($0.id).inserted }
        guard !wanted.isEmpty else { return }
        let configuration = URLSessionConfiguration.ephemeral
        configuration.proxyConfigurations = proxies
        configuration.httpShouldSetCookies = false
        configuration.timeoutIntervalForRequest = 15
        configuration.timeoutIntervalForResource = 40
        let session = URLSession(configuration: configuration)
        let store = Task { await Self.storeIcons(wanted.compactMap(\.appStore), session) }
        await withTaskGroup(of: (String, Data?).self) { group in
            for service in wanted { 
                group.addTask {
                    if let own = await Self.find(for: service, session) { return (service.id, own) }
                    guard let number = service.appStore, let address = await store.value[number] else { return (service.id, nil) }
                    return (service.id, await Self.best(of: [address], session))
                }
            }
            for await (id, data) in group { if let data { keep(data, for: id) } }
        }
        session.finishTasksAndInvalidate()
    }

    /// An opened page knows its icons for sure, even when the site turns away the request above.
    func learn(from view: WKWebView, _ service: Service) async {
        guard service.id != Service.web.id, images[service.id] == nil, let page = view.url,
              service.owns(page), let proxies = route.proxies else { return }
        let tags = try? await view.evaluateJavaScript(
            "[...document.querySelectorAll('link[rel*=icon]')].map((x) => x.outerHTML).join('')") as? String
        let configuration = URLSessionConfiguration.ephemeral
        configuration.proxyConfigurations = proxies
        let session = URLSession(configuration: configuration)
        defer { session.finishTasksAndInvalidate() }
        if let data = await Self.best(of: Self.candidates(in: tags ?? "", page: page), session) { keep(data, for: service.id) }
    }

    func forget(_ service: Service) {
        images[service.id] = nil
        try? FileManager.default.removeItem(at: file(service.id))
    }

    private func file(_ id: String) -> URL { folder.appending(path: id + ".png") }

    private func isFresh(_ service: Service) -> Bool {
        let saved = try? file(service.id).resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate
        return saved.map { Date.now.timeIntervalSince($0) < Self.freshFor } ?? false
    }

    private func keep(_ data: Data, for id: String) {
        guard let image = UIImage(data: data) else { return }
        images[id] = image
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try? data.write(to: file(id), options: .atomic)
    }

    // MARK: Looking for the icon

    nonisolated private static func find(for service: Service, _ session: URLSession) async -> Data? {
        var page = service.url, html = ""
        let answer: (Data, URLResponse)
        // A site that cannot be reached has no icon to offer either.
        do { answer = try await session.data(from: service.url) } catch { return nil }
        // A site may answer with a sign-in page of another one, for example Instagram with Facebook's.
        if answer.0.count < 4 << 20, let final = answer.1.url, service.owns(final) {
            html = String(decoding: answer.0, as: UTF8.self)
            page = final
        }
        return await best(of: candidates(in: html, page: page), session)
    }

    /// Addresses of the app icons, asked with one request to Apple.
    nonisolated private static func storeIcons(_ numbers: [Int], _ session: URLSession) async -> [Int: URL] {
        guard !numbers.isEmpty,
              let list = URL(string: "https://itunes.apple.com/lookup?id=" + numbers.map(String.init).joined(separator: ",")),
              let (data, _) = try? await session.data(from: list) else { return [:] }
        return storeIcons(in: data)
    }

    nonisolated static func storeIcons(in answer: Data) -> [Int: URL] {
        struct Answer: Decodable {
            struct App: Decodable { let trackId: Int?; let artworkUrl512: URL? }
            let results: [App]
        }
        let apps = (try? JSONDecoder().decode(Answer.self, from: answer))?.results ?? []
        return apps.reduce(into: [:]) { icons, app in
            if let number = app.trackId, let icon = app.artworkUrl512, icon.scheme == "https" { icons[number] = icon }
        }
    }

    /// The first address that gives a real picture, as a small square PNG.
    nonisolated private static func best(of addresses: [URL], _ session: URLSession) async -> Data? {
        for address in addresses.prefix(6) {
            guard let (data, response) = try? await session.data(from: address),
                  (response as? HTTPURLResponse)?.statusCode == 200, data.count < 2 << 20,
                  let image = UIImage(data: data), min(image.size.width, image.size.height) * image.scale >= 32,
                  let small = await image.byPreparingThumbnail(ofSize: CGSize(width: 180, height: 180)) else { continue }
            return small.pngData()
        }
        return nil
    }

    /// Icons named by the page, the largest first, then the two usual places.
    nonisolated static func candidates(in html: String, page: URL) -> [URL] {
        func value(_ name: String, _ tag: Substring) -> String? {
            let pattern = try? Regex("(?i)\\b\(name)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))")
            guard let found = pattern.flatMap({ tag.firstMatch(of: $0) }) else { return nil }
            return (1...3).compactMap { found.output[$0].substring }.first.map(String.init)
        }
        var named: [(url: URL, size: Int)] = []
        for match in html.matches(of: /(?i)<link\b[^>]*>/) {
            let tag = match.output
            guard let rel = value("rel", tag)?.lowercased(), rel.contains("icon"), !rel.contains("mask"),
                  let href = value("href", tag)?.replacingOccurrences(of: "&amp;", with: "&"),
                  !href.lowercased().contains(".svg"), value("type", tag)?.contains("svg") != true,
                  let url = URL(string: href, relativeTo: page)?.absoluteURL, url.scheme == "https" else { continue }
            let size = value("sizes", tag).flatMap { Int($0.prefix { $0.isNumber }) }
            named.append((url, size ?? (rel.contains("apple") ? 180 : 16)))
        }
        let usual = ["/apple-touch-icon.png", "/favicon.ico"].compactMap { URL(string: $0, relativeTo: page)?.absoluteURL }
        var seen: Set<URL> = []
        return (named.sorted { $0.size > $1.size }.map(\.url) + usual).filter { seen.insert($0).inserted }
    }
}
