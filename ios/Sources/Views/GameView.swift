import SwiftUI
import WebKit

/// Our own games, pages inside the app (see game/pack.py). They never touch the network, so the route does not matter.
struct Game: Identifiable {
    /// The name of the page file.
    let id: String
    let name: String
    let summary: String
    let sign: String
    let color: String
    /// Keeps the progress of the game apart from all the sites.
    let storeID: UUID

    static let all = [
        Game(id: "enot", name: "Енот и сто миллиардов", summary: "Разбивайте копилки. Работает без интернета",
             sign: "🦝", color: "E8663C", storeID: UUID(uuidString: "5E0B7A54-3D0F-4C7B-9B6E-0D1C2A9F8E35")!),
        Game(id: "cover", name: "Под прикрытием", summary: "Прячьтесь в толпе. Работает без интернета",
             sign: "🐧", color: "2F7F9E", storeID: UUID(uuidString: "A3C5D1F2-6B84-4E0A-8F37-52C9E07B14D6")!),
        Game(id: "normal", name: "The New Normal", summary: "Введите моду на смешную походку. Работает без интернета",
             sign: "🕺", color: "7A55C7", storeID: UUID(uuidString: "C8E21B7D-94A3-4D56-B1F0-3E6A7D2C5B49")!),
    ]
}

struct GameCard: View {
    let game: Game
    @State private var isPlaying = false

    var body: some View {
        Button { isPlaying = true } label: {
            HStack(spacing: 14) {
                Text(game.sign).font(.system(size: 32)).frame(width: 52, height: 52)
                    .background(Color(hex: game.color).gradient, in: .rect(cornerRadius: 14.5))
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 3) {
                    Text(game.name).font(.headline).foregroundStyle(Color(.ink))
                    Text(game.summary).font(.subheadline).foregroundStyle(Color(.quiet))
                }
                Spacer(minLength: 0)
            }
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("open-" + game.id)
        .card()
        .fullScreenCover(isPresented: $isPlaying) { GameView(game: game) }
    }
}

struct GameView: View {
    let game: Game
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var phase
    @State private var page: GamePage

    init(game: Game) {
        self.game = game
        _page = State(initialValue: GamePage(game))
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(game.name).font(.headline).foregroundStyle(Color(.ink))
                Spacer()
                Button("Закрыть") { Task { await page.save(); dismiss() } }.accessibilityIdentifier("close-game")
            }
            .padding(.horizontal, 16).frame(minHeight: 44)
            GameWeb(page: page).ignoresSafeArea(edges: .bottom)
        }
        .background(Color(.background).ignoresSafeArea())
        .onChange(of: phase) { if phase != .active { Task { await page.save() } } }
    }
}

@MainActor
final class GamePage {
    let view: WKWebView

    init(_ game: Game) {
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = WKWebsiteDataStore(forIdentifier: game.storeID)
        configuration.allowsInlineMediaPlayback = true
        view = WKWebView(frame: .zero, configuration: configuration)
        view.scrollView.bounces = false
        view.allowsLinkPreview = false
        guard let file = Bundle.main.url(forResource: game.id, withExtension: "html"),
              let text = try? String(contentsOf: file, encoding: .utf8) else { return }
        // The address belongs to nobody. It only names the place where the game keeps its progress.
        view.loadHTMLString(text, baseURL: URL(string: "https://\(game.id).freedomhub.invalid/"))
    }

    func save() async { _ = try? await view.evaluateJavaScript("save(); true") }
}

private struct GameWeb: UIViewRepresentable {
    let page: GamePage
    func makeUIView(context: Context) -> WKWebView { page.view }
    func updateUIView(_ view: WKWebView, context: Context) {}
}
