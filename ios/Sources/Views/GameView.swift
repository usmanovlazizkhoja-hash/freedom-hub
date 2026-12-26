import SwiftUI
import WebKit

/// Our own games, pages inside the app (see game/pack.py and game/folder.py). They never touch the network, so the
/// route does not matter.
struct Game: Identifiable {
    /// The name of the page file, or of the folder in games/ when the game consists of many files.
    let id: String
    let name: String
    let summary: String
    let sign: String
    let color: String
    /// Keeps the progress of the game apart from all the sites.
    let storeID: UUID
    var isFolder = false

    static let all = [
        Game(id: "chay", name: "Чайхана в Ташкенте", summary: "Готовьте плов и встречайте гостей",
             sign: "🍲", color: "C5283A", storeID: UUID(uuidString: "2D94F7A1-0C5E-4B38-A6D2-71E8B3C94F06")!, isFolder: true),
        Game(id: "karavan", name: "Карточный поход", summary: "Проведите караван по Шёлковому пути",
             sign: "🐪", color: "D9962F", storeID: UUID(uuidString: "84B1E6C3-5F2A-4D97-9E0B-C6A3D7285E1F")!, isFolder: true),
        Game(id: "silk", name: "Шёлковая фабрика", summary: "Постройте фабрику шёлка",
             sign: "🧵", color: "178A96", storeID: UUID(uuidString: "F06A3B9D-7E14-4C82-B5D9-1A8E4F72C063")!, isFolder: true),
        Game(id: "babushka", name: "Бабушка переезжает", summary: "Донесите диван с бабушкой",
             sign: "🛋️", color: "E8437F", storeID: UUID(uuidString: "6C27D8E5-B39F-4A10-8D46-E5F1709B2AC4")!, isFolder: true),
        Game(id: "enot", name: "Енот и сто миллиардов", summary: "Разбивайте копилки",
             sign: "🦝", color: "E8663C", storeID: UUID(uuidString: "5E0B7A54-3D0F-4C7B-9B6E-0D1C2A9F8E35")!),
        Game(id: "cover", name: "Под прикрытием", summary: "Прячьтесь в толпе",
             sign: "🐧", color: "2F7F9E", storeID: UUID(uuidString: "A3C5D1F2-6B84-4E0A-8F37-52C9E07B14D6")!),
        Game(id: "normal", name: "The New Normal", summary: "Введите моду на смешную походку",
             sign: "🕺", color: "7A55C7", storeID: UUID(uuidString: "C8E21B7D-94A3-4D56-B1F0-3E6A7D2C5B49")!),
    ]
}

struct GameCard: View {
    let game: Game
    @State private var isPlaying = false

    var body: some View {
        Button { isPlaying = true } label: {
            VStack(spacing: 8) {
                Text(game.sign).font(.system(size: 38)).frame(width: 64, height: 64)
                    .background(Color(hex: game.color).gradient, in: .rect(cornerRadius: 18))
                    .overlay { RoundedRectangle(cornerRadius: 18).strokeBorder(.white.opacity(0.35)) }
                    .accessibilityHidden(true)
                Text(game.name).font(.caption.weight(.semibold)).multilineTextAlignment(.center).lineLimit(2)
            }
            .frame(maxWidth: .infinity)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityHint(game.summary)
        .accessibilityIdentifier("open-" + game.id)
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
            GameWeb(page: page).ignoresSafeArea(edges: game.isFolder ? [] : .bottom)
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
        if game.isFolder {
            configuration.mediaTypesRequiringUserActionForPlayback = []
            configuration.setURLSchemeHandler(GameFiles(), forURLScheme: GameFiles.scheme)
        }
        view = WKWebView(frame: .zero, configuration: configuration)
        view.scrollView.bounces = false
        view.allowsLinkPreview = false
        if game.isFolder {
            // The saved game belongs to this address: changing it would lose the progress.
            view.scrollView.isScrollEnabled = false
            view.load(URLRequest(url: URL(string: "\(GameFiles.scheme)://\(game.id)/index.html")!))
            return
        }
        guard let file = Bundle.main.url(forResource: game.id, withExtension: "html"),
              let text = try? String(contentsOf: file, encoding: .utf8) else { return }
        // The address belongs to nobody. It only names the place where the game keeps its progress.
        view.loadHTMLString(text, baseURL: URL(string: "https://\(game.id).freedomhub.invalid/"))
    }

    func save() async { _ = try? await view.evaluateJavaScript("typeof save == 'function' && save(); true") }
}

/// Gives a game its own files from the folder games/ of the app, and nothing else.
final class GameFiles: NSObject, WKURLSchemeHandler {
    static let scheme = "freedomgame"
    private static let types = ["html": "text/html; charset=utf-8", "js": "text/javascript; charset=utf-8",
                                "css": "text/css; charset=utf-8", "webp": "image/webp", "woff2": "font/woff2"]

    func webView(_ webView: WKWebView, start task: WKURLSchemeTask) {
        guard let url = task.request.url, let game = url.host(), !url.path.contains(".."),
              let type = Self.types[url.pathExtension],
              let file = Bundle.main.resourceURL?.appending(path: "games/\(game)\(url.path)"),
              let data = try? Data(contentsOf: file),
              let answer = HTTPURLResponse(url: url, statusCode: 200, httpVersion: "HTTP/1.1",
                                           headerFields: ["Content-Type": type, "Content-Length": String(data.count)]) else {
            task.didFailWithError(URLError(.fileDoesNotExist))
            return
        }
        task.didReceive(answer)
        task.didReceive(data)
        task.didFinish()
    }

    func webView(_ webView: WKWebView, stop task: WKURLSchemeTask) {}
}

private struct GameWeb: UIViewRepresentable {
    let page: GamePage
    func makeUIView(context: Context) -> WKWebView { page.view }
    func updateUIView(_ view: WKWebView, context: Context) {}
}
