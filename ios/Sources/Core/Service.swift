import Foundation

/// A website shown in the catalogue. Each one keeps its sign-in in its own browser store.
struct Service: Codable, Identifiable, Hashable {
    enum Status: String, Codable {
        case works, limited, testing

        var title: String {
            switch self {
            case .works: "Работает"
            case .limited: "Есть ограничения"
            case .testing: "Проверяется"
            }
        }
    }

    let id: String
    var name: String
    var url: URL
    var category: String
    var summary: String
    /// Six hex digits, without "#".
    var color: String
    /// Domains that belong to the service, without "www.".
    var hosts: [String]
    let storeID: UUID
    /// Ask the site for its computer version.
    var desktop: Bool
    var status: Status
    /// Where the service is closed, or where it does not serve people itself.
    var note: String?
    /// The number of the service's app in the App Store, whose icon helps when the site itself does not open.
    var appStore: Int?
    /// Shown in the first folder too.
    var popular: Bool?

    static let ownCategory = "Мои сайты"

    /// Everything opened from the address bar that is not in the catalogue shares this store.
    static let web = Service(
        id: "web", name: "Интернет", url: URL(string: "https://duckduckgo.com/")!, category: "",
        summary: "", color: "475569", hosts: [],
        storeID: UUID(uuidString: "6C2B0B5E-3C0E-4B52-9C1D-5B0C0A7E1F01")!, desktop: false, status: .testing)

    static func own(name: String, url: URL) -> Service {
        let storeID = UUID()
        let host = Address.displayHost(url)
        return Service(id: "own-" + storeID.uuidString, name: name, url: url, category: ownCategory,
                       summary: host, color: "0E7490", hosts: [host], storeID: storeID,
                       desktop: false, status: .testing)
    }

    /// A service of the catalogue, not a site that the person typed or added.
    var isKnown: Bool { appStore != nil }

    func owns(_ url: URL) -> Bool {
        guard let host = url.host()?.lowercased() else { return false }
        return hosts.contains { host == $0 || host.hasSuffix("." + $0) }
    }

    func matches(_ query: String) -> Bool {
        let query = query.trimmingCharacters(in: .whitespaces)
        return query.isEmpty || ([name, id, summary] + hosts).contains { $0.localizedCaseInsensitiveContains(query) }
    }
}

struct Catalog: Codable {
    let version: Int
    let services: [Service]

    static func bundled(_ bundle: Bundle = .main) -> Catalog {
        guard let url = bundle.url(forResource: "catalog", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let catalog = try? JSONDecoder().decode(Catalog.self, from: data)
        else { preconditionFailure("catalog.json is missing or damaged") }
        return catalog
    }
}
