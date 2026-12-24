import SwiftUI
import WebKit

/// Our own game, a page inside the app (see game/pack.py). It never touches the network, so the route does not matter.
struct GameCard: View {
    @State private var isPlaying = false

    var body: some View {
        Button { isPlaying = true } label: {
            HStack(spacing: 14) {
                Text("🦝").font(.system(size: 32)).frame(width: 52, height: 52)
                    .background(Color(hex: "E8663C").gradient, in: .rect(cornerRadius: 14.5))
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 3) {
                    Text("Енот и сто миллиардов").font(.headline).foregroundStyle(Color(.ink))
                    Text("Наша игра. Работает без интернета").font(.subheadline).foregroundStyle(Color(.quiet))
                }
                Spacer(minLength: 0)
            }
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("open-game")
        .card()
        .fullScreenCover(isPresented: $isPlaying) { GameView() }
    }
}

struct GameView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var phase
    @State private var page = GamePage()

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text("Енот и сто миллиардов").font(.headline).foregroundStyle(Color(.ink))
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

    init() {
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = WKWebsiteDataStore(forIdentifier: UUID(uuidString: "5E0B7A54-3D0F-4C7B-9B6E-0D1C2A9F8E35")!)
        configuration.allowsInlineMediaPlayback = true
        view = WKWebView(frame: .zero, configuration: configuration)
        view.scrollView.bounces = false
        view.allowsLinkPreview = false
        guard let file = Bundle.main.url(forResource: "enot", withExtension: "html"),
              let text = try? String(contentsOf: file, encoding: .utf8) else { return }
        // The address belongs to nobody. It only names the place where the game keeps its progress.
        view.loadHTMLString(text, baseURL: URL(string: "https://enot.freedomhub.invalid/"))
    }

    func save() async { _ = try? await view.evaluateJavaScript("save(); true") }
}

private struct GameWeb: UIViewRepresentable {
    let page: GamePage
    func makeUIView(context: Context) -> WKWebView { page.view }
    func updateUIView(_ view: WKWebView, context: Context) {}
}
