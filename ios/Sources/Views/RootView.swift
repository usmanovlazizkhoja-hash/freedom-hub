import SwiftUI

struct RootView: View {
    @Environment(Browser.self) private var browser
    @Environment(Library.self) private var library
    @Environment(Connection.self) private var connection
    @State private var section = Section.home
    @State private var showsServer = false

    enum Section { case home, tabs, history, downloads, settings }

    var body: some View {
        @Bindable var browser = browser
        @Bindable var connection = connection
        ZStack {
            TabView(selection: $section) {
                HomeView().tabItem { Label("Главная", systemImage: "square.grid.2x2.fill") }.tag(Section.home)
                TabsView(goHome: { section = .home })
                    .tabItem { Label("Вкладки", systemImage: "square.on.square") }.tag(Section.tabs)
                    .badge(browser.tabs.count)
                HistoryView().tabItem { Label("История", systemImage: "clock") }.tag(Section.history)
                DownloadsView().tabItem { Label("Загрузки", systemImage: "arrow.down.circle") }.tag(Section.downloads)
                SettingsView(showsServer: $showsServer).tabItem { Label("Настройки", systemImage: "gearshape") }.tag(Section.settings)
            }
            .accessibilityHidden(browser.isOpen)
            if browser.isOpen, let tab = browser.selected {
                BrowserView(tab: tab, showHome: { section = .home; browser.isOpen = false },
                            showTabs: { section = .tabs; browser.isOpen = false },
                            showServer: { section = .settings; showsServer = true; browser.isOpen = false })
                    .id(tab.id)
                    .transition(.move(edge: .bottom))
                    .zIndex(1)
            }
        }
        .animation(.snappy(duration: 0.25), value: browser.isOpen)
        .onOpenURL { connection.offered = ServerCode($0.absoluteString) }
        .sheet(item: $connection.offered) { ConnectView(code: $0) }
        .alert("Открыто уже \(Browser.tabLimit) вкладок", isPresented: $browser.limitReached) {
            Button("Показать вкладки") { section = .tabs; browser.isOpen = false }
            Button("Отмена", role: .cancel) {}
        } message: {
            Text("Закройте одну из них, чтобы открыть новую.")
        }
    }
}
