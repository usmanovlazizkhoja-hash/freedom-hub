import SwiftUI

@main
struct FreedomHubApp: App {
    @State private var library: Library
    @State private var downloads: Downloads
    @State private var connection: Connection
    @State private var browser: Browser
    @AppStorage("theme") private var theme = Theme.dark

    init() {
        let library = Library()
        let downloads = Downloads()
        let connection = Connection()
        _library = State(initialValue: library)
        _downloads = State(initialValue: downloads)
        _connection = State(initialValue: connection)
        _browser = State(initialValue: Browser(library: library, downloads: downloads, route: connection.route))
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(library)
                .environment(downloads)
                .environment(connection)
                .environment(browser)
                .environment(browser.icons)
                .preferredColorScheme(theme.scheme)
                .task { await connection.check() }
                .task(id: library.services.count) { await browser.icons.refresh(library.services) }
                .onReceive(NotificationCenter.default.publisher(
                    for: UIApplication.didReceiveMemoryWarningNotification)) { _ in browser.freeMemory() }
                .onReceive(NotificationCenter.default.publisher(
                    for: UIApplication.willResignActiveNotification)) { _ in library.flush() }
                .onReceive(NotificationCenter.default.publisher(
                    for: UIApplication.willTerminateNotification)) { _ in library.flush() }
        }
    }
}

enum Theme: String, CaseIterable, Identifiable {
    case dark, light, system
    var id: Self { self }

    var title: String {
        switch self {
        case .dark: "Тёмная"
        case .light: "Светлая"
        case .system: "Как на iPhone"
        }
    }

    var scheme: ColorScheme? {
        switch self {
        case .dark: .dark
        case .light: .light
        case .system: nil
        }
    }
}
