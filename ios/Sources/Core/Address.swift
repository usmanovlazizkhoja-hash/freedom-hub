import Foundation

enum Address {
    /// Turns what a person typed into a page: an address if it looks like one, otherwise a search.
    static func page(for text: String) -> URL? {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return nil }
        return site(for: text) ?? search(text)
    }

    /// Only http and https addresses. "example.com" becomes "https://example.com".
    static func site(for text: String) -> URL? {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, text.rangeOfCharacter(from: .whitespaces) == nil else { return nil }
        let lower = text.lowercased()
        let hasScheme = lower.hasPrefix("https://") || lower.hasPrefix("http://")
        guard let url = URL(string: hasScheme ? text : "https://" + text),
              url.user() == nil, let host = url.host(), host.contains("."),
              !host.hasPrefix("."), !host.hasSuffix("."), !host.contains("..")
        else { return nil }
        return url
    }

    static func search(_ text: String) -> URL? {
        guard var parts = URLComponents(string: "https://duckduckgo.com/") else { return nil }
        parts.queryItems = [URLQueryItem(name: "q", value: text)]
        // URLComponents leaves "+" as is, and servers read it as a space.
        let query = parts.percentEncodedQuery?.replacingOccurrences(of: "+", with: "%2B")
        parts.percentEncodedQuery = query
        return parts.url
    }

    static func displayHost(_ url: URL) -> String {
        let host = url.host()?.lowercased() ?? ""
        return host.hasPrefix("www.") ? String(host.dropFirst(4)) : host
    }
}

/// What the browser does with a link.
enum LinkPolicy {
    enum Decision: Equatable { case open, askToLeave, ignore }

    static func decide(_ url: URL, mainFrame: Bool, tapped: Bool) -> Decision {
        switch url.scheme?.lowercased() {
        case "https", "http", "about":
            return .open
        case "blob", "data":
            // As a whole page these are used to fake a site under an empty address.
            return mainFrame && tapped ? .ignore : .open
        case "file", "javascript", nil:
            return .ignore
        default:
            // tel:, mailto:, instagram:// and so on: only after a tap, never by themselves.
            return tapped ? .askToLeave : .ignore
        }
    }

    /// Google refuses to sign people in inside embedded browsers.
    static func isGoogleSignIn(_ url: URL?) -> Bool {
        guard let host = url?.host()?.lowercased() else { return false }
        return host == "accounts.google.com" || host == "accounts.youtube.com"
    }
}
