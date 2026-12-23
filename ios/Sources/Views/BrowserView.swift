import SwiftUI
import WebKit

struct BrowserView: View {
    let tab: Tab
    let showHome: () -> Void
    let showTabs: () -> Void
    let showServer: () -> Void

    @Environment(Browser.self) private var browser
    @Environment(Library.self) private var library
    @Environment(\.openURL) private var openURL
    @State private var address = ""
    @State private var isEditing = false
    @State private var isClearing = false
    @FocusState private var focused: Bool

    var body: some View {
        @Bindable var tab = tab
        VStack(spacing: 0) {
            topBar
            ProgressView(value: tab.progress).progressViewStyle(.linear).scaleEffect(y: 0.6)
                .opacity(tab.isLoading ? 1 : 0).accessibilityHidden(!tab.isLoading)
            if LinkPolicy.isGoogleSignIn(tab.url) { googleNote }
            ZStack {
                Color(.background)
                if let webView = tab.webView { WebPage(webView: webView) }
                if tab.seemsClosed {
                    ClosedView(service: tab.service, retry: { tab.reload() }, showServer: showServer)
                } else if let problem = tab.problem {
                    ProblemView(problem: problem, retry: { tab.reload() }, leave: { openURL(tab.url) })
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            bottomBar
        }
        .background(Color(.background).ignoresSafeArea())
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isModal)
        .confirmationDialog("Открыть другое приложение?", isPresented: .init(
            get: { tab.leaving != nil }, set: { if !$0 { tab.leaving = nil } }), titleVisibility: .visible,
            presenting: tab.leaving) { url in
            Button("Открыть") { openURL(url) }
        } message: { _ in
            Text("Ссылка ведёт за пределы Freedom Hub.")
        }
        .confirmationDialog("Выйти из «\(tab.service.name)»?", isPresented: $isClearing, titleVisibility: .visible) {
            Button("Выйти и очистить", role: .destructive) { Task { await browser.clear(tab.service) } }
        } message: {
            Text("Вход и сохранённые данные этого сайта удалятся. Другие сервисы не изменятся.")
        }
    }

    private var topBar: some View {
        HStack(spacing: 10) {
            if isEditing {
                TextField("Адрес или запрос", text: $address)
                    .focused($focused)
                    .keyboardType(.webSearch).textInputAutocapitalization(.never).autocorrectionDisabled()
                    .submitLabel(.go)
                    .onSubmit {
                        isEditing = false
                        if let page = Address.page(for: address) { browser.go(to: page, from: tab) }
                    }
                Button("Отмена") { isEditing = false }
            } else {
                Button {
                    address = tab.url.absoluteString
                    isEditing = true
                    focused = true
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: tab.isSecure ? "lock.fill" : "exclamationmark.triangle.fill")
                            .font(.caption)
                            .foregroundStyle(tab.isSecure ? Color(.good) : Color(.caution))
                            .opacity(tab.isLoading && !tab.isSecure ? 0 : 1)
                            .accessibilityLabel(tab.isSecure ? "Соединение защищено" : "Соединение не защищено")
                        Text(Address.displayHost(tab.url)).lineLimit(1).truncationMode(.head)
                            .foregroundStyle(Color(.ink))
                            .accessibilityIdentifier("domain")
                        if browser.usesNode {
                            Image(systemName: "shield.fill").font(.caption).foregroundStyle(Color(.quiet))
                                .accessibilityLabel("Через мой сервер")
                        }
                    }
                    .frame(maxWidth: .infinity)
                }
                Button(tab.isLoading ? "Остановить" : "Обновить",
                       systemImage: tab.isLoading ? "xmark" : "arrow.clockwise") {
                    if tab.isLoading { tab.stop() } else { tab.reload() }
                }
                .labelStyle(.iconOnly)
            }
        }
        .padding(.horizontal, 14).frame(minHeight: 44)
        .background(Color(.surface), in: .rect(cornerRadius: 14))
        .padding(.horizontal, 12).padding(.vertical, 6)
    }

    private var googleNote: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Google не разрешает вход внутри таких приложений. YouTube можно смотреть без входа, а с аккаунтом лучше в Safari.")
                .font(.footnote).foregroundStyle(Color(.ink))
            Button("Открыть сервис в Safari") { openURL(tab.service.url) }.font(.footnote.bold())
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .card()
        .padding(.horizontal, 12).padding(.bottom, 6)
    }

    private var bottomBar: some View {
        HStack {
            button("Назад", "chevron.left") { tab.back() }.disabled(!tab.canGoBack)
            button("Вперёд", "chevron.right") { tab.forward() }.disabled(!tab.canGoForward)
            button("Главная", "square.grid.2x2.fill", action: showHome)
                .accessibilityIdentifier("browser-home")
            button("Вкладки", "square.on.square", action: showTabs)
                .accessibilityIdentifier("browser-tabs")
            Menu {
                if tab.service.id != Service.web.id {
                    Button(library.isFavorite(tab.service) ? "Убрать из избранного" : "В избранное",
                           systemImage: library.isFavorite(tab.service) ? "star.slash" : "star") {
                        library.toggleFavorite(tab.service)
                    }
                }
                ShareLink(item: tab.url) { Label("Поделиться", systemImage: "square.and.arrow.up") }
                Button("Открыть в Safari", systemImage: "safari") { openURL(tab.url) }
                Button(tab.isDesktop ? "Версия для телефона" : "Версия для компьютера",
                       systemImage: tab.isDesktop ? "iphone" : "desktopcomputer") { tab.toggleDesktop() }
                Button("Закрыть вкладку", systemImage: "xmark.square") { browser.close(tab) }
                Button("Выйти и очистить данные", systemImage: "rectangle.portrait.and.arrow.right",
                       role: .destructive) { isClearing = true }
            } label: {
                Image(systemName: "ellipsis.circle").frame(maxWidth: .infinity, minHeight: 44)
            }
            .accessibilityLabel("Ещё")
        }
        .font(.title3)
        .padding(.horizontal, 8)
        .background(Color(.surface).ignoresSafeArea(edges: .bottom))
    }

    private func button(_ title: String, _ icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) { Image(systemName: icon).frame(maxWidth: .infinity, minHeight: 44) }
            .accessibilityLabel(title)
    }
}

/// Shows a web view that belongs to a tab, without owning it.
private struct WebPage: UIViewRepresentable {
    let webView: WKWebView

    func makeUIView(context: Context) -> UIView { UIView() }

    func updateUIView(_ box: UIView, context: Context) {
        guard webView.superview !== box else { return }
        box.subviews.forEach { $0.removeFromSuperview() }
        webView.frame = box.bounds
        webView.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        box.addSubview(webView)
    }
}

/// A known service did not open without a server: says why and what to do.
struct ClosedView: View {
    let service: Service
    let retry: () -> Void
    let showServer: () -> Void

    var body: some View {
        ContentUnavailableView {
            VStack(spacing: 14) {
                ServiceTile(service, size: 72)
                Text("\(service.name) не открылся")
            }
        } description: {
            Text("Похоже, он закрыт в вашей сети. Его открывает свой сервер в другой стране: подключите сервер в настройках, и \(service.name) будет открываться через него.")
        } actions: {
            Button("Мой сервер", action: showServer).buttonStyle(.borderedProminent)
            Button("Повторить", action: retry)
        }
        .background(Color(.background))
        .accessibilityIdentifier("closed")
    }
}

private struct ProblemView: View {
    let problem: Tab.Problem
    let retry: () -> Void
    let leave: () -> Void

    var body: some View {
        ContentUnavailableView {
            Label(problem.title, systemImage: "exclamationmark.triangle")
        } description: {
            Text(problem.advice)
        } actions: {
            Button("Повторить", action: retry).buttonStyle(.borderedProminent)
            if problem == .noEncryption || problem == .slow { Button("Открыть в Safari", action: leave) }
        }
        .background(Color(.background))
        .accessibilityIdentifier("problem")
    }
}
