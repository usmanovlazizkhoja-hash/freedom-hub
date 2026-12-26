package freedomhub.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.ScriptHandler
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import freedomhub.core.LinkPolicy.Decision
import java.util.UUID

/** One open site. Its web view can be dropped to free memory; the address stays. */
class Tab(val service: Service, url: String, private val browser: Browser, val opener: Tab? = null) {
    sealed class Problem(val title: String, val advice: String) {
        data object RouteBlocked : Problem("Сервер не настроен",
            "Сервер включён, но им нельзя воспользоваться. Проверьте его в настройках: напрямую сайты сейчас не открываются.")
        data object Offline : Problem("Нет интернета", "Проверьте Wi-Fi или мобильную сеть и попробуйте ещё раз.")
        data object NodeUnavailable : Problem("Сервер не отвечает",
            "Сайты не открываются напрямую, пока ваш сервер включён. Попробуйте позже или проверьте его в настройках.")
        data object NodeKey : Problem("Сервер не принял ключ", "Подключите сервер заново его кодом: «Настройки», «Мой сервер».")
        data object NodeRefused : Problem("Сервер не смог открыть сайт",
            "Сам сервер работает, но сайт через него не ответил. Проверьте адрес или попробуйте позже.")
        data object NotFound : Problem("Сайт не найден", "Проверьте, правильно ли написан адрес.")
        data object Unsafe : Problem("Соединение небезопасно",
            "Сайт не смог подтвердить, что он настоящий. Лучше не вводить на нём пароли.")
        data object NoEncryption : Problem("Сайт работает без защиты",
            "Он не умеет шифровать связь, и введённое на нём могут увидеть чужие. Freedom Hub такие сайты не открывает.")
        data object Slow : Problem("Сайт долго не отвечает",
            "Возможно, он не работает или закрыт в вашей стране. Откройте его в обычном браузере: если и там пусто, дело не в приложении.")
        data object Silent : Problem("Сайт не отвечает",
            "Возможно, он не работает или закрыт в вашей сети. Попробуйте ещё раз немного позже.")
        data object Crashed : Problem("Страница закрылась", "Сайту не хватило памяти. Откройте его заново.")
        data class Other(val text: String) : Problem("Страница не открылась", text)
    }

    /** A question that a site asks. The person answers it on the screen. */
    class Question(val title: String, val text: String, val yes: String, val permissions: List<String> = emptyList(),
                   val answer: (Boolean) -> Unit)

    class FileRequest(val params: WebChromeClient.FileChooserParams, val answer: (Array<Uri>?) -> Unit)

    val id: String = UUID.randomUUID().toString()
    var url by mutableStateOf(url)
        private set
    var title by mutableStateOf("")
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var isSecure by mutableStateOf(false)
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var canGoForward by mutableStateOf(false)
        private set
    var problem by mutableStateOf<Problem?>(null)
        private set
    var isDesktop by mutableStateOf(service.desktop)
        private set
    var view by mutableStateOf<WebView?>(null)
        private set
    /** A video on the whole screen. */
    var fullscreen by mutableStateOf<View?>(null)
        private set
    var question by mutableStateOf<Question?>(null)
        private set
    var files by mutableStateOf<FileRequest?>(null)

    internal var lastUsed = System.nanoTime()
    private var leaveFullscreen: WebChromeClient.CustomViewCallback? = null
    /** The last http address that was replaced with https, to notice a site that keeps sending us back. */
    private var secured: String? = null
    /** The address whose answer became a file. The end of that file is not the business of the page. */
    private var handedOver: String? = null
    private var failed: String? = null
    /** A window opened by a site that has not shown anything yet. */
    private var isBlank = opener != null
    private var pageFiles: PageFiles? = null
    private var fit: ScriptHandler? = null
    /** The width of a computer page that is already wholly on the screen. */
    private var fitted = 0
    /** The site that may play protected music and films while this tab is open. */
    private var protectedFor: String? = null
    private val clock = Handler(Looper.getMainLooper())
    private val slow = Runnable { if (view != null && isLoading && problem == null) problem = Problem.Slow }

    /** A page that has become wider keeps its scale, so it is moved away once until its whole width is visible. */
    private val moveAway = Runnable {
        val page = view ?: return@Runnable
        page.evaluateJavascript("document.documentElement.clientWidth") { text ->
            val width = text.toIntOrNull() ?: 0
            if (page !== view || width <= fitted) return@evaluateJavascript
            if (width > page.width / page.resources.displayMetrics.density + 1) page.zoomBy(0.1f)
            fitted = width
        }
    }

    // Loading

    @SuppressLint("SetJavaScriptEnabled")
    internal fun wake(): WebView? {
        view?.let { return it }
        if (!Profiles.supported) return null
        if (browser.ready != true) {
            if (browser.ready == false) problem = Problem.RouteBlocked
            return null
        }
        val new = WebView(browser.context)
        Profiles.attach(new, service)
        new.setBackgroundColor(Color.TRANSPARENT)
        new.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = true
            setSupportMultipleWindows(true)
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            setGeolocationEnabled(true)
        }
        showAs(new, isDesktop)
        if (browser.usesNode) WebViewCompat.addDocumentStartJavaScript(new, Route.CALLS_OFF, setOf("*"))
        pageFiles = PageFiles.attach(new, browser.downloads)
        new.webViewClient = Client()
        new.webChromeClient = Chrome()
        new.setDownloadListener { address, _, _, type, _ -> download(address, type) }
        view = new
        return new
    }

    /** Opens the saved address in a fresh web view. Always a plain page request, never a repeated form. */
    fun start() {
        if (view != null) return
        problem = null
        wake()?.let {
            began()
            it.loadUrl(url)
        }
    }

    /** Starts to wait for the first words of a page. */
    private fun began() {
        handedOver = null
        isLoading = true
        isSecure = false
        progress = 0f
        clock.removeCallbacks(slow)
        clock.postDelayed(slow, PATIENCE)
    }

    fun open(url: String) {
        this.url = url
        problem = null
        secured = null
        wake()?.let {
            began()
            it.loadUrl(url)
        }
    }

    fun reload() {
        if (problem != null || view?.url == null) return open(url)
        began()
        view?.reload()
    }

    fun stop() {
        clock.removeCallbacks(slow)
        isLoading = false
        view?.stopLoading()
    }

    fun back() {
        problem = null
        view?.goBack()
    }

    fun forward() {
        problem = null
        view?.goForward()
    }

    fun toggleDesktop() {
        isDesktop = !isDesktop
        view?.let { showAs(it, isDesktop) }
        open(url)
    }

    /**
     * Asks for the computer version the way the system browser does: no word about a phone,
     * but still openly an app's browser ("wv") with its real version.
     */
    private fun showAs(view: WebView, desktop: Boolean) {
        val own = WebSettings.getDefaultUserAgent(view.context)
        view.settings.userAgentString =
            if (desktop) own.replaceFirst(Regex("""\([^)]*\)"""), "(X11; Linux x86_64; wv)").replace(" Mobile ", " ") else own
        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            val about = WebSettingsCompat.getUserAgentMetadata(view.settings)
            WebSettingsCompat.setUserAgentMetadata(view.settings, UserAgentMetadata.Builder(about)
                .setMobile(!desktop).setPlatform(if (desktop) "Linux" else "Android").build())
        }
        fit?.remove()
        fit = if (desktop && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT))
            WebViewCompat.addDocumentStartJavaScript(view, FIT, setOf("*")) else null
    }

    /** Frees memory. The page loads again when the tab is opened. */
    fun sleep() {
        val old = view ?: return
        view = null
        pageFiles = null
        fit = null
        clock.removeCallbacks(slow)
        endFullscreen()
        question?.answer?.invoke(false)
        question = null
        files?.answer?.invoke(null)
        files = null
        clock.removeCallbacks(moveAway)
        old.stopLoading()
        old.webChromeClient = null
        old.webViewClient = WebViewClient()
        (old.parent as? android.view.ViewGroup)?.removeView(old)
        old.destroy()
        isLoading = false
        canGoBack = false
        canGoForward = false
    }

    internal fun forget() = browser.close(this)

    fun pause() { view?.onPause() }
    fun resume() { view?.onResume() }

    fun answer(yes: Boolean) {
        val asked = question ?: return
        question = null
        asked.answer(yes)
    }

    fun endFullscreen() {
        fullscreen = null
        leaveFullscreen?.onCustomViewHidden()
        leaveFullscreen = null
    }

    private fun sync(view: WebView) {
        if (view !== this.view) return
        canGoBack = view.canGoBack()
        canGoForward = view.canGoForward()
        val current = view.url
        if (current != null && Address.isWeb(current)) {
            isSecure = current.startsWith("https://") && view.certificate != null && problem == null
            isBlank = false
            if (current != url) {
                url = current
                browser.tabsChanged()
            }
        }
    }

    /** A service of the catalogue that does not open without a server is most likely closed in this network. */
    val seemsClosed: Boolean
        get() = !browser.usesNode && service.isKnown && service.owns(url) &&
            (problem == Problem.Slow || problem == Problem.Silent || problem == Problem.NotFound)

    private fun fail(url: String, problem: Problem) {
        if (Address.isWeb(url)) this.url = url
        failed = url
        clock.removeCallbacks(slow)
        isLoading = false
        isSecure = false
        this.problem = problem
    }

    private fun download(address: String, type: String?) {
        val current = view ?: return
        val agent = current.settings.userAgentString
        val page = Address.host(url)
        handedOver = address
        // The news of the file's end may even come first.
        if (failed == address) problem = null
        when (address.substringBefore(':')) {
            "https" -> {
                val cookies = Profiles.of(service).cookieManager
                browser.downloads.start(address) { hop ->
                    buildMap {
                        put("User-Agent", agent)
                        if (page != null) put("Referer", "https://$page/")
                        // The sign-in of the site itself, needed for files that only you may get.
                        cookies.getCookie(hop)?.let { put("Cookie", it) }
                    }
                }
            }
            "blob" -> pageFiles?.take(address, type)
            "data" -> browser.downloads.startData(address)
        }
        clock.removeCallbacks(slow)
        isLoading = false
        // The site opened a window only for this file.
        if (isBlank) browser.close(this)
    }

    /** Asks before another app opens. */
    private fun askToLeave(target: String) {
        val holder = if (isBlank && opener != null) opener else this
        if (holder !== this) browser.close(this)
        holder.question = Question("Открыть другое приложение?", "Ссылка ведёт за пределы Freedom Hub.", "Открыть") { yes ->
            if (yes) holder.leave(target)
        }
    }

    private fun leave(target: String) {
        val intent = runCatching {
            Intent.parseUri(target, Intent.URI_INTENT_SCHEME).apply {
                // A site may name a program, but not a particular hidden screen inside it.
                addCategory(Intent.CATEGORY_BROWSABLE)
                component = null
                selector = null
                clipData = null
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }.getOrNull() ?: return
        val spare = intent.getStringExtra("browser_fallback_url")?.let(Address::secured)
        intent.replaceExtras(null as android.os.Bundle?)
        runCatching { browser.context.startActivity(intent) }.onFailure {
            if (spare != null) open(spare) else question =
                Question("Такого приложения нет", "На телефоне нет приложения, которое открывает эту ссылку.", "Понятно") {}
        }
    }

    // What the page reports

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val target = request.url.toString()
            // A site may not turn itself into a page of a store. From one page of a store to another is fine.
            if (request.isForMainFrame && LinkPolicy.isStore(target) && !LinkPolicy.isStore(url)) {
                if (request.hasGesture()) askToLeave(target)
                return true
            }
            return when (LinkPolicy.decide(target, request.isForMainFrame, request.hasGesture())) {
                Decision.Open -> {
                    if (request.isForMainFrame) {
                        problem = null
                        began()
                    }
                    false
                }
                Decision.Secure -> {
                    val better = Address.secured(target)
                    if (secured != target && better != null) {
                        secured = target
                        view.loadUrl(better)
                    } else {
                        fail(target, Problem.NoEncryption)
                    }
                    true
                }
                Decision.AskToLeave -> { askToLeave(target); true }
                Decision.Ignore -> true
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (view !== this@Tab.view) return
            fitted = 0
            clock.removeCallbacks(moveAway)
            if (isDesktop) repeat(30) { clock.postDelayed(moveAway, (it + 1) * 500L) }
            // The engine shows its own page after a failure. It must not hide our message.
            isLoading = problem == null || problem == Problem.Slow
            sync(view)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            if (view !== this@Tab.view) return
            // The page has begun to arrive.
            clock.removeCallbacks(slow)
            if (problem == Problem.Slow) problem = null
            sync(view)
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (view !== this@Tab.view) return
            isLoading = false
            sync(view)
            if (problem != null || !Address.isWeb(url)) return
            secured = null
            browser.library.record(title, url, service)
            browser.icons.learn(view, service)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame || view !== this@Tab.view) return
            // The key was refused a moment ago: that is the real reason.
            if (problem == Problem.NodeKey || request.url.toString() == handedOver) return
            fail(request.url.toString(), problem(error.description.toString(), browser.usesNode))
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            if (error.url == view.url || error.url == url) fail(error.url, Problem.Unsafe)
        }

        override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String, realm: String) {
            val route = browser.route
            // The key goes only to the node, never to a site that asks for a password with the same words.
            if (route is Route.Node && host.equals(route.address.host, ignoreCase = true) && realm == Route.REALM) {
                if (handler.useHttpAuthUsernamePassword()) return handler.proceed(route.address.user, route.key)
                fail(url, Problem.NodeKey)
            }
            handler.cancel()
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            if (view === this@Tab.view) {
                sleep()
                problem = Problem.Crashed
            }
            return true
        }
    }

    // Windows, questions and permissions asked by a site

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, value: Int) {
            progress = value / 100f
            sync(view)
        }

        override fun onReceivedTitle(view: WebView, text: String?) {
            if (view === this@Tab.view && problem == null) title = text.orEmpty()
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, result: Message): Boolean {
            val popup = browser.openPopup(this@Tab) ?: return false
            (result.obj as WebView.WebViewTransport).webView = popup.view
            result.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) = browser.close(this@Tab)

        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            files?.answer?.invoke(null)
            files = FileRequest(params) { callback.onReceiveValue(it) }
            return true
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            val camera = PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources
            val sound = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
            // A player asks again for every song. One answer is enough.
            if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID in request.resources && request.origin.toString() == protectedFor)
                return request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
            if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID in request.resources && request.origin.scheme == "https" && question == null) {
                question = Question("Разрешить защищённую музыку и видео?",
                    "Просит сайт ${request.origin.host}. Без этого музыка и фильмы на нём не играют. Сайт получит номер этого телефона для защиты от копирования.",
                    "Разрешить") { yes ->
                    if (yes) {
                        protectedFor = request.origin.toString()
                        request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                    } else {
                        request.deny()
                    }
                }
                return
            }
            if ((!camera && !sound) || request.origin.scheme != "https" || question != null) return request.deny()
            val what = if (camera && sound) "камеру и микрофон" else if (camera) "камеру" else "микрофон"
            val wanted = buildList {
                if (camera) add(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                if (sound) add(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
            }
            question = Question("Разрешить $what?", "Просит сайт ${request.origin.host}. Разрешение действует, пока открыта страница.",
                "Разрешить", buildList {
                    if (camera) add(Manifest.permission.CAMERA)
                    if (sound) add(Manifest.permission.RECORD_AUDIO)
                }) { yes -> if (yes) request.grant(wanted.toTypedArray()) else request.deny() }
        }

        override fun onPermissionRequestCanceled(request: PermissionRequest) { question = null }

        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
            if (!origin.startsWith("https://") || question != null) return callback.invoke(origin, false, false)
            question = Question("Показать сайту, где вы?", "Просит сайт ${Address.displayHost(origin)}.", "Показать",
                listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) { yes ->
                callback.invoke(origin, yes, false)
            }
        }

        override fun onGeolocationPermissionsHidePrompt() { question = null }

        override fun onShowCustomView(shown: View, callback: CustomViewCallback) {
            leaveFullscreen = callback
            fullscreen = shown
        }

        override fun onHideCustomView() {
            fullscreen = null
            leaveFullscreen = null
        }
    }

    companion object {
        /** How long a site may stay silent before the person is told about it. */
        private const val PATIENCE = 12_000L

        /** Pages made for a computer are often wider than a phone. This makes the whole width visible. */
        private val FIT = """
            if (window === top) addEventListener("DOMContentLoaded", () => {
                let soon = 0, changes = 0
                const check = () => {
                    soon = 0
                    if (!document.body || changes > 3) return
                    // Some pages cut what does not fit, so the big blocks are measured too.
                    let wide = Math.max(document.documentElement.scrollWidth, document.body.scrollWidth), level = [document.body]
                    for (let depth = 0; depth < 8 && level.length && level.length < 200; depth++) {
                        for (const block of level) wide = Math.max(wide, block.getBoundingClientRect().width)
                        level = level.flatMap((block) => [...block.children])
                    }
                    const now = document.documentElement.clientWidth
                    if (wide <= now + 1 || now >= 1280) return
                    changes++
                    let metas = [...document.querySelectorAll("meta[name=viewport]")]
                    if (!metas.length) {
                        metas = [document.createElement("meta")]
                        metas[0].name = "viewport"
                        document.head.append(metas[0])
                    }
                    for (const meta of metas) meta.content = "width=" + Math.min(Math.ceil(wide), 1280)
                }
                const later = () => { soon = soon || setTimeout(check, 300) }
                new MutationObserver(later).observe(document.documentElement, { childList: true, subtree: true })
                addEventListener("load", later)
                check()
            })
        """.trimIndent()

        /** [name] is the engine's own name of the error, for example "net::ERR_TIMED_OUT". */
        internal fun problem(name: String, usesNode: Boolean): Problem {
            val error = name.removePrefix("net::")
            return when {
                error == "ERR_INTERNET_DISCONNECTED" || error == "ERR_NETWORK_ACCESS_DENIED" -> Problem.Offline
                error == "ERR_CLEARTEXT_NOT_PERMITTED" -> Problem.NoEncryption
                error == "ERR_TUNNEL_CONNECTION_FAILED" -> Problem.NodeRefused
                error == "ERR_PROXY_AUTH_UNSUPPORTED" || error == "ERR_PROXY_AUTH_REQUESTED" -> Problem.NodeKey
                error.startsWith("ERR_PROXY") || error == "ERR_NO_SUPPORTED_PROXIES" ||
                    error == "ERR_MANDATORY_PROXY_CONFIGURATION_FAILED" -> Problem.NodeUnavailable
                error.startsWith("ERR_CERT") || error.startsWith("ERR_SSL") -> Problem.Unsafe
                error == "ERR_NAME_NOT_RESOLVED" -> if (usesNode) Problem.NodeUnavailable else Problem.NotFound
                error.startsWith("ERR_CONNECTION") || error.endsWith("TIMED_OUT") || error == "ERR_EMPTY_RESPONSE" ||
                    error == "ERR_ADDRESS_UNREACHABLE" || error == "ERR_NETWORK_CHANGED" ->
                    if (usesNode) Problem.NodeUnavailable else Problem.Silent
                error == "ERR_HTTP_RESPONSE_CODE_FAILURE" ->
                    Problem.Other("Сайт ответил отказом. Он может быть перегружен или не пускать без входа. Попробуйте позже.")
                else -> Problem.Other("Попробуйте ещё раз. Причина: $error.")
            }
        }
    }
}
