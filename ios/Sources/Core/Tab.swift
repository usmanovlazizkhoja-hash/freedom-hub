import Foundation
import Observation
import WebKit

/// One open site. Its web view can be dropped to free memory; the address stays.
@MainActor
@Observable
final class Tab: NSObject, Identifiable {
    enum Problem: Equatable {
        case routeBlocked, offline, nodeUnavailable, notFound, unsafe, noEncryption, slow, silent, crashed, other(String)

        var title: String {
            switch self {
            case .routeBlocked: "Сервер не настроен"
            case .offline: "Нет интернета"
            case .nodeUnavailable: "Сервер не отвечает"
            case .notFound: "Сайт не найден"
            case .unsafe: "Соединение небезопасно"
            case .noEncryption: "Сайт работает без защиты"
            case .slow: "Сайт долго не отвечает"
            case .silent: "Сайт не отвечает"
            case .crashed: "Страница закрылась"
            case .other: "Страница не открылась"
            }
        }

        var advice: String {
            switch self {
            case .routeBlocked: "Сервер включён, но не заполнен. Проверьте его в настройках: напрямую сайты сейчас не открываются."
            case .offline: "Проверьте Wi-Fi или мобильную сеть и попробуйте ещё раз."
            case .nodeUnavailable: "Сайты не открываются напрямую, пока ваш сервер включён. Попробуйте позже или проверьте его в настройках."
            case .notFound: "Проверьте, правильно ли написан адрес."
            case .unsafe: "Сайт не смог подтвердить, что он настоящий. Лучше не вводить на нём пароли."
            case .noEncryption: "Он не умеет шифровать связь, и введённое на нём могут увидеть чужие. Freedom Hub такие сайты не открывает."
            case .slow: "Возможно, он не работает или закрыт в вашей стране. Откройте его в Safari: если и там пусто, дело не в приложении."
            case .silent: "Возможно, он не работает или закрыт в вашей сети. Попробуйте ещё раз немного позже."
            case .crashed: "Сайту не хватило памяти. Откройте его заново."
            case .other(let text): text
            }
        }
    }

    /// How long a site may stay silent before the person is told about it.
    static let patience = Duration.seconds(12)

    let id = UUID()
    let service: Service
    private(set) var url: URL
    private(set) var title = ""
    private(set) var progress = 0.0
    private(set) var isLoading = false
    private(set) var isSecure = false
    private(set) var canGoBack = false
    private(set) var canGoForward = false
    private(set) var problem: Problem?
    private(set) var isDesktop: Bool
    /// A link that wants to open another app. The person decides.
    var leaving: URL?

    private(set) var webView: WKWebView?
    @ObservationIgnored var lastUsed = Date.now
    @ObservationIgnored private var observations: [NSKeyValueObservation] = []
    @ObservationIgnored private weak var browser: Browser?
    /// The tab whose site opened this window.
    @ObservationIgnored weak var opener: Tab?
    @ObservationIgnored private var waiting: Task<Void, Never>?
    /// Something of the page has arrived, so the lock and the address tell the truth.
    @ObservationIgnored private var hasArrived = false
    /// The page on the screen, or the address a person asked for. `url` already changes while a site redirects.
    @ObservationIgnored private var shown: URL?
    /// The last http address that was replaced with https, to notice a site that keeps sending us back.
    @ObservationIgnored private var secured: URL?

    init(service: Service, url: URL, browser: Browser) {
        self.service = service
        self.url = url
        self.browser = browser
        isDesktop = service.desktop
    }

    // MARK: Loading

    /// Creates the web view if needed. `configuration` comes from WebKit when a site opens a window.
    @discardableResult
    func wake(popup configuration: WKWebViewConfiguration? = nil) -> WKWebView? {
        if let webView { return webView }
        guard let browser, let store = browser.stores.store(service) else {
            problem = .routeBlocked
            return nil
        }
        // A window comes with the script settings of its opener. Its own scripts must not replace those.
        configuration?.userContentController = WKUserContentController()
        let configuration = configuration ?? {
            let new = WKWebViewConfiguration()
            new.websiteDataStore = store
            new.allowsInlineMediaPlayback = true
            new.preferences.isElementFullscreenEnabled = true
            return new
        }()
        let view = WKWebView(frame: .zero, configuration: configuration)
        view.navigationDelegate = self
        view.uiDelegate = self
        view.allowsBackForwardNavigationGestures = true
        view.isOpaque = false
        view.backgroundColor = .systemBackground
        let refresh = UIRefreshControl()
        refresh.addTarget(self, action: #selector(pulled(_:)), for: .valueChanged)
        view.scrollView.refreshControl = refresh
        webView = view
        setScripts(view)
        watch(view)
        return view
    }

    /// Opens the saved address in a fresh web view. Always a plain page request, never a repeated form.
    func start() {
        guard webView == nil else { return }
        problem = nil
        shown = url
        wake()?.load(URLRequest(url: url))
    }

    func open(_ url: URL) {
        self.url = url
        shown = url
        problem = nil
        secured = nil
        wake()?.load(URLRequest(url: url))
    }

    func reload() {
        if problem != nil || webView?.url == nil { open(url) } else { webView?.reload() }
    }

    func stop() { webView?.stopLoading() }
    func back() { problem = nil; webView?.goBack() }
    func forward() { problem = nil; webView?.goForward() }

    private func setScripts(_ view: WKWebView) {
        let scripts = view.configuration.userContentController
        scripts.removeAllUserScripts()
        if browser?.usesNode == true {
            scripts.addUserScript(WKUserScript(
                source: Route.callsOff, injectionTime: .atDocumentStart, forMainFrameOnly: false))
        }
        scripts.removeScriptMessageHandler(forName: "fit", contentWorld: Self.ownWorld)
        if isDesktop {
            scripts.add(WidthReceiver { [weak self] in self?.fit($0) }, contentWorld: Self.ownWorld, name: "fit")
            scripts.addUserScript(WKUserScript(
                source: Self.measure, injectionTime: .atDocumentEnd, forMainFrameOnly: true, in: Self.ownWorld))
        }
    }

    /// Our script runs apart from the scripts of the page: they do not see each other.
    private static let ownWorld = WKContentWorld.world(name: "FreedomHub")

    /// Pages made for a computer are often wider than a phone, and some of them cannot even be scrolled sideways.
    /// This reports the width of the widest big block. Nothing else leaves the page.
    private static let measure = """
        (() => {
            let soon = 0, reports = 0
            const check = () => {
                soon = 0
                if (!document.body || reports > 3) return
                let wide = Math.max(document.documentElement.scrollWidth, document.body.scrollWidth), level = [document.body]
                for (let depth = 0; depth < 8 && level.length && level.length < 200; depth++) {
                    for (const block of level) wide = Math.max(wide, block.getBoundingClientRect().width)
                    level = level.flatMap(block => [...block.children])
                }
                if (wide > document.documentElement.clientWidth + 1) {
                    reports++
                    webkit.messageHandlers.fit.postMessage(Math.ceil(wide))
                }
            }
            const later = () => { soon = soon || setTimeout(check, 300) }
            new MutationObserver(later).observe(document.documentElement, { childList: true, subtree: true })
            addEventListener("load", later)
            check()
        })()
        """

    /// Lays the page out in its own width and moves away from it until the whole width is on the screen.
    /// `pageZoom` does not fit here: with it `100vw` stays the width of the phone, and WhatsApp is cut.
    private func fit(_ width: Double) {
        guard isDesktop, let webView, webView.bounds.width > 0, width.isFinite, width > webView.bounds.width else { return }
        let width = min(width, 1280)
        let scale = webView.bounds.width / width
        Task { [weak webView] in
            _ = try? await webView?.callAsyncJavaScript("""
                let metas = [...document.querySelectorAll("meta[name=viewport]")]
                if (!metas.length) {
                    metas = [document.createElement("meta")]
                    metas[0].name = "viewport"
                    document.head.append(metas[0])
                }
                for (const meta of metas) meta.content = `width=${width}, initial-scale=${scale}, minimum-scale=${scale}`
                """, arguments: ["width": width, "scale": scale], in: nil, contentWorld: Self.ownWorld)
            // A page that is already open keeps its old scale, so the scale is set by hand once it is allowed.
            for _ in 0..<20 {
                guard let view = webView?.scrollView else { return }
                if view.minimumZoomScale <= scale + 0.01 {
                    if view.zoomScale > scale + 0.01 { view.setZoomScale(scale, animated: false) }
                    return
                }
                try? await Task.sleep(for: .milliseconds(100))
            }
        }
    }

    func toggleDesktop() {
        isDesktop.toggle()
        if let webView { setScripts(webView) }
        open(url)
    }

    /// Frees memory. The page loads again when the tab is opened.
    func sleep() {
        observations = []
        waiting?.cancel()
        webView?.stopLoading()
        webView?.navigationDelegate = nil
        webView?.uiDelegate = nil
        webView = nil
        isLoading = false
        canGoBack = false
        canGoForward = false
    }

    @objc private func pulled(_ sender: UIRefreshControl) {
        reload()
        sender.endRefreshing()
    }

    private func watch(_ view: WKWebView) {
        let sync: (WKWebView) -> Void = { [weak self] view in
            MainActor.assumeIsolated { self?.sync(view) }
        }
        observations = [
            view.observe(\.title) { view, _ in sync(view) },
            view.observe(\.url) { view, _ in sync(view) },
            view.observe(\.estimatedProgress) { view, _ in sync(view) },
            view.observe(\.isLoading) { view, _ in sync(view) },
            view.observe(\.canGoBack) { view, _ in sync(view) },
            view.observe(\.canGoForward) { view, _ in sync(view) },
            view.observe(\.hasOnlySecureContent) { view, _ in sync(view) },
        ]
    }

    private func sync(_ view: WKWebView) {
        guard view === webView else { return }
        title = view.title ?? ""
        progress = view.estimatedProgress
        isLoading = view.isLoading
        canGoBack = view.canGoBack
        canGoForward = view.canGoForward
        isSecure = hasArrived && view.url?.scheme == "https" && view.hasOnlySecureContent
        if let current = view.url, current.scheme == "https" || current.scheme == "http", current != url {
            url = current
            browser?.tabsChanged()
        }
    }

    /// A service of the catalogue that does not open without a server is most likely closed in this network.
    var seemsClosed: Bool {
        guard let problem, browser?.usesNode != true, service.isKnown, service.owns(url) else { return false }
        return [.slow, .silent, .notFound].contains(problem)
    }

    private func fail(_ error: Error) {
        let error = error as NSError
        waiting?.cancel()
        // Cancelled by the person, or handed over to a download or to another app.
        if error.domain == NSURLErrorDomain && error.code == NSURLErrorCancelled { return }
        if error.domain == "WebKitErrorDomain" && (error.code == 102 || error.code == 204) { return }
        if let failed = error.userInfo[NSURLErrorFailingURLErrorKey] as? URL { url = failed }
        problem = Self.problem(for: error, usesNode: browser?.usesNode == true)
    }

    static func problem(for error: NSError, usesNode: Bool) -> Problem {
        guard error.domain == NSURLErrorDomain else {
            // Errors of the node itself arrive in other domains.
            return usesNode ? .nodeUnavailable : .other(error.localizedDescription)
        }
        switch error.code {
        case NSURLErrorNotConnectedToInternet, NSURLErrorDataNotAllowed, NSURLErrorInternationalRoamingOff:
            return .offline
        case NSURLErrorServerCertificateUntrusted, NSURLErrorServerCertificateHasBadDate,
             NSURLErrorServerCertificateHasUnknownRoot, NSURLErrorServerCertificateNotYetValid,
             NSURLErrorAppTransportSecurityRequiresSecureConnection:
            return .unsafe
        case NSURLErrorSecureConnectionFailed:
            // Networks that close a site often cut the connection right here.
            return usesNode ? .unsafe : .silent
        case NSURLErrorCannotFindHost, NSURLErrorDNSLookupFailed:
            return usesNode ? .nodeUnavailable : .notFound
        case NSURLErrorCannotConnectToHost, NSURLErrorNetworkConnectionLost, NSURLErrorTimedOut:
            return usesNode ? .nodeUnavailable : .silent
        default:
            return .other(error.localizedDescription)
        }
    }
}

// MARK: - Navigation

extension Tab: WKNavigationDelegate {
    func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction, preferences: WKWebpagePreferences,
                 decisionHandler: @escaping @MainActor (WKNavigationActionPolicy, WKWebpagePreferences) -> Void) {
        preferences.preferredContentMode = isDesktop ? .desktop : .recommended
        guard let target = action.request.url else { return decisionHandler(.cancel, preferences) }
        if action.shouldPerformDownload { return decisionHandler(.download, preferences) }
        let mainFrame = action.targetFrame?.isMainFrame ?? true
        let tapped = action.navigationType == .linkActivated
        switch decide(target, mainFrame: mainFrame, tapped: tapped) {
        case .open:
            if mainFrame { problem = nil }
            decisionHandler(Self.allowHere, preferences)
        case .secure:
            decisionHandler(.cancel, preferences)
            if (action.request.httpMethod ?? "GET") == "GET", secured != target, let better = Address.secured(target) {
                secured = target
                webView.load(URLRequest(url: better))
            } else {
                url = target
                problem = .noEncryption
            }
        case .askToLeave:
            leaving = target
            decisionHandler(.cancel, preferences)
        case .ignore:
            decisionHandler(.cancel, preferences)
            // A window that was opened only to lead to a store has nothing to show.
            if mainFrame, opener != nil, !hasArrived, LinkPolicy.isStore(target) { browser?.close(self) }
        }
    }

    /// iOS may answer a link, a script or a redirect by opening the site's own app or the App Store, past Freedom Hub
    /// and past the node. This answer of WebKit (_WKNavigationActionPolicyAllowWithoutTryingAppLink) keeps it here.
    private static let allowHere = WKNavigationActionPolicy(rawValue: WKNavigationActionPolicy.allow.rawValue + 2) ?? .allow

    /// A site may not send a person to a store by itself. From one page of a store to another is fine.
    private func decide(_ target: URL, mainFrame: Bool, tapped: Bool) -> LinkPolicy.Decision {
        if mainFrame, LinkPolicy.isStore(target), !LinkPolicy.isStore(shown) { return tapped ? .askToLeave : .ignore }
        return LinkPolicy.decide(target, mainFrame: mainFrame, tapped: tapped)
    }

    func webView(_ webView: WKWebView, decidePolicyFor response: WKNavigationResponse,
                 decisionHandler: @escaping @MainActor (WKNavigationResponsePolicy) -> Void) {
        let disposition = (response.response as? HTTPURLResponse)?
            .value(forHTTPHeaderField: "Content-Disposition")?.lowercased() ?? ""
        let attachment = response.isForMainFrame && disposition.hasPrefix("attachment")
        decisionHandler(attachment || !response.canShowMIMEType ? .download : .allow)
    }

    func webView(_ webView: WKWebView, navigationAction: WKNavigationAction, didBecome download: WKDownload) {
        browser?.downloads.start(download)
    }

    func webView(_ webView: WKWebView, navigationResponse: WKNavigationResponse, didBecome download: WKDownload) {
        browser?.downloads.start(download)
    }

    func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
        hasArrived = false
        waiting?.cancel()
        waiting = Task { [weak self] in
            try? await Task.sleep(for: Self.patience)
            guard !Task.isCancelled, let self, self.isLoading, self.problem == nil else { return }
            self.problem = .slow
        }
    }

    func webView(_ webView: WKWebView, didCommit navigation: WKNavigation!) {
        hasArrived = true
        shown = webView.url
        waiting?.cancel()
        if problem == .slow { problem = nil }
        sync(webView)
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        secured = nil
        guard let url = webView.url else { return }
        guard let browser else { return }
        browser.library.record(title: webView.title ?? "", url: url, service: service)
        Task { await browser.icons.learn(from: webView, service) }
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) { fail(error) }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        fail(error)
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        sleep()
        problem = .crashed
    }
}

// MARK: - Windows, questions and permissions asked by a site

extension Tab: WKUIDelegate {
    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration,
                 for action: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        guard let target = action.request.url else { return nil }
        // An empty address is normal here: many sign-in windows get theirs a moment later.
        let decision = target.absoluteString.isEmpty
            ? .open : decide(target, mainFrame: true, tapped: action.navigationType == .linkActivated)
        switch decision {
        case .open, .secure:
            if let popup = browser?.openPopup(from: self, url: target, configuration: configuration) { return popup }
            webView.load(action.request)
        case .askToLeave:
            leaving = target
        case .ignore:
            break
        }
        return nil
    }

    func webViewDidClose(_ webView: WKWebView) { browser?.close(self) }

    func webView(_ webView: WKWebView, requestMediaCapturePermissionFor origin: WKSecurityOrigin,
                 initiatedByFrame frame: WKFrameInfo, type: WKMediaCaptureType,
                 decisionHandler: @escaping @MainActor (WKPermissionDecision) -> Void) {
        decisionHandler(origin.protocol == "https" ? .prompt : .deny)
    }

    func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping @MainActor () -> Void) {
        ask(frame, message, on: webView, actions: [.init(title: "Понятно", style: .default) { _ in completionHandler() }],
            otherwise: completionHandler)
    }

    func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping @MainActor (Bool) -> Void) {
        ask(frame, message, on: webView, actions: [
            .init(title: "Отмена", style: .cancel) { _ in completionHandler(false) },
            .init(title: "Да", style: .default) { _ in completionHandler(true) },
        ], otherwise: { completionHandler(false) })
    }

    func webView(_ webView: WKWebView, runJavaScriptTextInputPanelWithPrompt prompt: String, defaultText: String?,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping @MainActor (String?) -> Void) {
        let alert = UIAlertController(title: frame.securityOrigin.host, message: prompt, preferredStyle: .alert)
        alert.addTextField { $0.text = defaultText }
        alert.addAction(.init(title: "Отмена", style: .cancel) { _ in completionHandler(nil) })
        alert.addAction(.init(title: "Готово", style: .default) { [weak alert] _ in
            completionHandler(alert?.textFields?.first?.text)
        })
        show(alert, on: webView) { completionHandler(nil) }
    }

    private func ask(_ frame: WKFrameInfo, _ message: String, on webView: WKWebView,
                     actions: [UIAlertAction], otherwise: () -> Void) {
        let alert = UIAlertController(title: frame.securityOrigin.host, message: message, preferredStyle: .alert)
        actions.forEach(alert.addAction)
        show(alert, on: webView, otherwise: otherwise)
    }

    /// WebKit needs exactly one answer, so a question that cannot be shown is answered at once.
    private func show(_ alert: UIAlertController, on webView: WKWebView, otherwise: () -> Void) {
        guard var top = webView.window?.rootViewController else { return otherwise() }
        while let next = top.presentedViewController { top = next }
        guard !(top is UIAlertController), !top.isBeingDismissed else { return otherwise() }
        top.present(alert, animated: true)
    }
}

/// The page's settings keep a receiver for as long as they live, so it must not hold the tab.
private final class WidthReceiver: NSObject, WKScriptMessageHandler {
    private let receive: (Double) -> Void
    init(_ receive: @escaping (Double) -> Void) { self.receive = receive }

    func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
        if let width = message.body as? Double { receive(width) }
    }
}
