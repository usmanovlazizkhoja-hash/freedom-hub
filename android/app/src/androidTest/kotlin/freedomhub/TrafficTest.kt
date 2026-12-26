package freedomhub

import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebViewCompat
import freedomhub.core.Browser
import freedomhub.core.Connection
import freedomhub.core.DownloadItem
import freedomhub.core.Icons
import freedomhub.ui.Game
import freedomhub.core.Downloads
import freedomhub.core.KeyBox
import freedomhub.core.Library
import freedomhub.core.NodeAddress
import freedomhub.core.Profiles
import freedomhub.core.Route
import freedomhub.core.Service
import freedomhub.core.Tab
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * Checks with our own test site (ios/TestSite) and test nodes on the computer that runs the emulator,
 * see .github/workflows/android.yml. "hidden" and "hidden6" can be found only by the node.
 */
@RunWith(AndroidJUnit4::class)
class TrafficTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val key = InstrumentationRegistry.getArguments().getString("hubKey").orEmpty()
    private val folder = File(runner.targetContext.cacheDir, UUID.randomUUID().toString())
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var activity: MainActivity
    private val opened = mutableListOf<Browser>()

    /** Reached directly this is the computer; the node has its own name for it, so both ways lead to one site. */
    private val near = "10.0.2.2"
    private fun page(name: String, path: String = "/") =
        "https://${if (name == near) near else "$name.hub-check.example.com"}:9443$path"

    private val node = Route.Node(NodeAddress(near, 18443, "ci", true), key)

    @Before fun setUp() {
        assumeTrue("no test node", key.isNotEmpty())
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity = it }
    }

    @After fun tearDown() {
        if (!::scenario.isInitialized) return
        main { opened.forEach { it.closeAll() } }
        scenario.close()
        folder.deleteRecursively()
    }

    private fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        runner.runOnMainSync { result = runCatching(action) }
        return result!!.getOrThrow()
    }

    /** A slow emulator needs more time: `-e patience 10`. */
    private val patience = InstrumentationRegistry.getArguments().getString("patience")?.toInt() ?: 1

    private fun waitUntil(what: String, state: () -> String = { "" }, seconds: Int = 40, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000L * patience
        while (System.currentTimeMillis() < end) {
            if (main(done)) return
            Thread.sleep(200)
        }
        throw AssertionError("waited too long: $what ${main(state)}")
    }

    private fun browser(route: Route): Browser {
        val browser = main {
            Browser(activity, Library(activity.browser.library.catalog, File(folder, "library.json")),
                Downloads(activity, route, File(folder, "Downloads")), route).also(opened::add)
        }
        waitUntil("route") { browser.ready != null }
        return browser
    }

    private fun visit(url: String, browser: Browser, service: Service = Service.own("test", url)): Tab {
        // The page is put on the screen: without a size it does not know its width.
        val tab = main {
            browser.open(url, service)
            browser.selected!!.also { tab -> tab.view?.let { activity.addContentView(it, ViewGroup.LayoutParams(-1, -1)) } }
        }
        waitUntil("page $url", { "${tab.problem} loading=${tab.isLoading} title=${tab.title} url=${tab.url}" }) { tab.problem.let { it != null && it != Tab.Problem.Slow } || (!tab.isLoading && tab.title.isNotEmpty() && tab.title != url) }
        return tab
    }

    /** Runs an async script in the page and returns its text. */
    private fun script(code: String, view: WebView): String {
        main { view.evaluateJavascript(
            "window.hubAnswer = null; (async () => { $code })().then((x) => hubAnswer = String(x), (e) => hubAnswer = 'error ' + e)", null) }
        var answer: String? = null
        waitUntil("script") {
            view.evaluateJavascript("window.hubAnswer") { if (it != "null") answer = it }
            answer != null
        }
        return JSONObject("{\"a\":$answer}").getString("a")
    }

    private fun script(code: String, tab: Tab) = script(code, main { tab.view!! })

    private fun udp(tab: Tab) = JSONObject(script("return await (await fetch('/udp', {cache: 'no-store'})).text()", tab))

    // Traffic

    @Test fun nodeLooksUpNamesAndReachesIPv6() {
        val browser = browser(node)
        for (name in listOf("hidden", "hidden6")) {
            val tab = visit(page(name), browser)
            assertNull(name, tab.problem)
            assertEquals(name, "Hub test", tab.title)
            assertTrue(tab.isSecure)
        }
    }

    /** The control for the DNS record: without a node the phone does ask for the name. */
    @Test fun phoneLooksUpNamesWithoutNode() {
        assertEquals(Tab.Problem.NotFound, visit(page("control"), browser(Route.Direct)).problem)
    }

    @Test fun plainNodeWorksToo() {
        val plain = Route.Node(NodeAddress(near, 18080, "ci", false), key)
        assertEquals("Hub test", visit(page("hidden"), browser(plain)).title)
    }

    @Test fun wrongKeyOpensNothing() {
        // The site is reachable directly, so opening it would be a leak.
        val tab = visit(page(near), browser(node.copy(key = "wrong")))
        assertEquals(Tab.Problem.NodeKey, tab.problem)
        assertNotEquals("Hub test", tab.title)
    }

    @Test fun deadNodeNeverFallsBackToDirect() {
        val dead = Route.Node(NodeAddress(near, 9, "ci", true), "k")
        val browser = browser(dead)
        assertEquals(Tab.Problem.NodeUnavailable, visit(page(near), browser).problem)
        assertFalse(Connection.reaches(dead, page(near)))
        main { browser.downloads.start(page(near, "/file")) { emptyMap() } }
        waitUntil("failure") { browser.downloads.items[0].state == DownloadItem.State.Failed }
    }

    @Test fun blockedRouteOpensNothing() {
        val browser = browser(Route.Blocked)
        val tab = visit(page(near), browser)
        assertEquals(Tab.Problem.RouteBlocked, tab.problem)
        assertNull(main { tab.view })
    }

    @Test fun nodeCheckTellsTheTruth() {
        assertTrue(Connection.reaches(node, page("hidden")))
        assertTrue(Connection.reaches(Route.Direct, page(near)))
        assertFalse(Connection.reaches(node.copy(key = "wrong"), page("hidden")))
    }

    @Test fun requestsSocketsAndStreamsUseNode() {
        val browser = browser(node)
        val tab = visit(page("hidden"), browser)
        val before = udp(tab)
        assertEquals("HTTP/2.0", script("return await (await fetch('/proto', {cache: 'no-store'})).text()", tab))
        assertEquals("ping", script("""
            return await new Promise((done) => {
                const socket = new WebSocket('wss://' + location.host + '/ws')
                socket.onopen = () => socket.send('ping')
                socket.onmessage = (event) => done(event.data)
                socket.onerror = () => done('error')
            })""", tab))
        assertEquals("${20 shl 20}", script("return (await (await fetch('/big')).arrayBuffer()).byteLength", tab))
        assertEquals("206 0123456789abcdef", script("""
            const answer = await fetch('/big', {headers: {Range: 'bytes=16-31'}, cache: 'no-store'})
            return answer.status + ' ' + await answer.text()""", tab))
        // The site offers HTTP/3. Several new visits give the browser every chance to try it.
        repeat(4) {
            main { tab.reload() }
            Thread.sleep(1000)
        }
        waitUntil("page") { !tab.isLoading }
        assertEquals("HTTP/3 went around the node", before.getInt("quic"), udp(tab).getInt("quic"))
    }

    @Test fun videoCallsCannotGoAroundNode() {
        val ask = """
            const frame = document.body.appendChild(document.createElement('iframe'))
            const popup = document.createElement('iframe')
            popup.srcdoc = '<p>x'
            document.body.appendChild(popup)
            const early = typeof popup.contentWindow.RTCPeerConnection
            await new Promise((done) => setTimeout(done, 1000))
            return [typeof RTCPeerConnection, typeof frame.contentWindow.RTCPeerConnection, early,
                typeof popup.contentWindow.RTCPeerConnection, typeof WebTransport].join(' ')"""
        val direct = visit(page(near), browser(Route.Direct))
        assertEquals("function function function function function", script(ask, direct))
        val hidden = visit(page("hidden"), browser(node))
        val blocked = script(ask, hidden)
        println("HUB calls with the switch: $blocked")

        // Why this is needed: the same profile and node, only without our switch.
        val bare = main {
            WebView(activity).also {
                WebViewCompat.setProfile(it, hidden.service.storeID)
                it.settings.javaScriptEnabled = true
                it.webViewClient = object : android.webkit.WebViewClient() {
                    override fun onReceivedHttpAuthRequest(view: WebView, handler: android.webkit.HttpAuthHandler, host: String, realm: String) =
                        handler.proceed("ci", key)
                }
                it.loadUrl(page("hidden"))
            }
        }
        waitUntil("bare page") { bare.progress == 100 && bare.title == "Hub test" }
        val before = udp(hidden)
        script("""
            const call = new RTCPeerConnection({iceServers: [{urls: 'stun:$near:3478'}]})
            call.createDataChannel('x')
            await call.setLocalDescription(await call.createOffer())
            await new Promise((done) => setTimeout(done, 4000))
            return ''""", bare)
        println("HUB calls without the switch sent ${udp(hidden).getInt("stun") - before.getInt("stun")} packets around the node")
        val quic = udp(hidden).getInt("quic")
        println("HUB webtransport: " + script(
            "const t = new WebTransport('https://$near:9443/'); return await Promise.race([t.ready.then(() => 'open', (e) => 'refused ' + e), new Promise((d) => setTimeout(() => d('late'), 4000))])", bare))
        println("HUB webtransport packets around the node: ${udp(hidden).getInt("quic") - quic}")
        main { bare.destroy() }
        assertEquals("undefined undefined undefined undefined undefined", blocked)
    }

    @Test fun nodeLostInTheMiddle() {
        val browser = browser(Route.Node(NodeAddress(near, 18081, "ci", false), key))
        val tab = visit(page(near), browser)
        assertEquals("Hub test", tab.title)
        visit(page("stop"), browser) // this name switches the node off
        main { tab.reload() }
        waitUntil("a message about the node") { tab.problem == Tab.Problem.NodeUnavailable }
        // This page could be reached directly, so opening it would be a leak.
        assertEquals(Tab.Problem.NodeUnavailable, visit(page(near), browser).problem)
    }

    // Sign-ins, crashes, addresses and downloads

    @Test fun signInsAreSeparateSurviveAndClear() {
        val read = "return (localStorage.getItem('user') ?? 'none') + ' ' + (document.cookie || 'none')"
        val services = listOf("one", "two").map { Service.own(it, page(near)) }
        val first = browser(Route.Direct)
        for (service in services) {
            val tab = visit(page(near), first, service)
            assertEquals("none none", script(read, tab))
            script("""localStorage.setItem('user', '${service.name}')
                document.cookie = 'user=${service.name}; max-age=3600; secure'""", tab)
        }
        main { first.closeAll() }

        val second = browser(Route.Direct)
        for (service in services) {
            assertEquals("${service.name} user=${service.name}", script(read, visit(page(near), second, service)))
        }
        var cleared = false
        main { second.clear(services[0]) { cleared = true } }
        waitUntil("clearing") { cleared }
        assertEquals(listOf(services[1].id), main { second.tabs.map { it.service.id } })
        assertEquals("none none", script(read, visit(page(near), second, services[0])))
        assertEquals("two user=two", script(read, visit(page(near), second, services[1])))
    }

    @Test fun tabComesBackAfterItsPageCrashes() {
        val browser = browser(Route.Direct)
        val tab = visit(page(near, "/deep"), browser)
        main { tab.view!!.loadUrl("chrome://crash") }
        waitUntil("crash") { tab.problem == Tab.Problem.Crashed }
        main { tab.reload() }
        waitUntil("page after crash") { tab.problem == null && tab.view != null && !tab.isLoading && tab.title == "Hub test" }
        assertTrue(tab.url.endsWith("/deep"))
    }

    @Test fun insecureSitesAreNotOpened() {
        val browser = browser(Route.Direct)
        assertEquals(Tab.Problem.NoEncryption, visit(page(near, "/insecure"), browser).problem)
        val tab = visit("http://$near:9443/", browser)
        assertEquals(Tab.Problem.NoEncryption, tab.problem)
    }

    @Test fun computerPagesFitTheScreen() {
        val browser = browser(Route.Direct)
        val tab = visit(page(near, "/wide"), browser)
        main { tab.toggleDesktop() }
        var width = ""
        waitUntil("the whole width", { width }) {
            tab.view!!.evaluateJavascript("innerWidth + ' ' + document.documentElement.scrollWidth") { width = it.trim('"') }
            width.split(' ').mapNotNull(String::toIntOrNull).let { it.size == 2 && it[0] >= 700 && it[1] <= it[0] + 1 }
        }
    }

    @Test fun silentSiteIsExplained() {
        val browser = browser(Route.Direct)
        val tab = main { browser.open(page(near, "/silent"), Service.own("test", page(near))); browser.selected!! }
        waitUntil("a message about the silent site") { tab.problem == Tab.Problem.Slow }
        assertFalse(tab.isSecure)
        main { tab.open(page(near)) }
        waitUntil("page") { tab.problem == null && tab.title == "Hub test" && tab.isSecure }
    }

    /** A known service whose site does not exist, as in a network that closes it. */
    @Test fun closedServiceIsExplainedAndHasAnIcon() {
        val service = Service.own("TikTok", "https://closed.invalid/").copy(appStore = 835599320)
        val tab = visit(service.url, browser(Route.Direct), service)
        assertTrue(main { tab.seemsClosed })
        val other = visit(service.url, browser(node), service)
        assertTrue(main { other.problem != null && !other.seemsClosed })
        val icons = main { Icons(Route.Direct, File(folder, "store")).also { it.refresh(listOf(service)) } }
        waitUntil("the icon from the App Store") { icons[service] != null }
    }

    @Test fun iconComesFromTheSiteThroughNode() {
        val service = Service.own("icon", page("hidden", "/icon"))
        val icons = main { Icons(node, File(folder, "icons")).also { it.refresh(listOf(service)) } }
        waitUntil("icon") { icons[service] != null }
        assertTrue(main { Icons(node, File(folder, "icons"))[service] != null })
    }

    @Test fun gamesKeepTheirProgress() {
        for (game in Game.entries) {
            fun ask(page: WebView, code: String, right: String) {
                var answer = ""
                waitUntil("${game.id}: $code", { answer }) { page.evaluateJavascript(code) { answer = it }; answer == right }
            }
            if (game.isFolder) {
                val whole = "location.host == '${game.id}.freedomhub.invalid' && document.readyState == 'complete' && document.fonts.size > 0" +
                    " && [...document.images].every(i => !i.getAttribute('src') || i.naturalWidth > 0)"
                val first = main { game.page(activity) }
                ask(first, whole, "true")
                ask(first, "localStorage.setItem('hub-check', '1'); true", "true")
                Thread.sleep(1000)
                main { first.destroy() }
                val second = main { game.page(activity) }
                ask(second, whole, "true")
                ask(second, "localStorage.getItem('hub-check')", "\"1\"")
                ask(second, "fetch('https://example.com/', { mode: 'no-cors' }).then(() => window.out = 'open', () => window.out = 'closed'); true", "true")
                ask(second, "window.out", "\"closed\"")
                ask(second, "localStorage.removeItem('hub-check'); true", "true")
                if (game.id == "silk") for (i in 1..6) {
                    Thread.sleep(2000)
                    main { second.evaluateJavascript("[window.fps, innerWidth, innerHeight, document.hidden].join(' ')") { println("HUB silk $it") } }
                }
                main { second.destroy() }
                continue
            }
            val ready = "typeof S == 'object' && typeof save == 'function'"
            val first = main { game.page(activity) }
            ask(first, ready, "true")
            ask(first, "S.mute = true; save(); S.mute", "true")
            main { first.destroy() }
            val second = main { game.page(activity) }
            ask(second, ready, "true")
            ask(second, "S.mute", "true")
            ask(second, "S.mute = false; save(); S.mute", "false")
            main { second.destroy() }
        }
    }

    @Test fun onlyRecentTabsStayAwake() {
        val browser = browser(Route.Direct)
        repeat(6) { visit(page(near, "/$it"), browser, Service.web) }
        assertEquals(Browser.AWAKE_LIMIT, main { browser.tabs.count { it.view != null } })
        main { repeat(3) { browser.open(page(near)) } }
        assertEquals(Browser.TAB_LIMIT, main { browser.tabs.size })
        assertTrue(main { browser.limitReached })
        assertEquals(Browser.TAB_LIMIT, main { browser(Route.Direct, browser.library).tabs.size })
    }

    private fun browser(route: Route, library: Library) =
        Browser(activity, library, Downloads(activity, route, File(folder, "Downloads")), route).also(opened::add)

    @Test fun signInWindowReturnsToItsPage() {
        val browser = browser(Route.Direct)
        val tab = visit(page(near), browser)
        main {
            tab.view!!.settings.javaScriptCanOpenWindowsAutomatically = true
            tab.view!!.evaluateJavascript("addEventListener('message', (e) => document.title = e.data); void open('/window')", null)
        }
        waitUntil("window") { browser.selected !== tab && browser.selected?.title == "Hub test" }
        val window = main { browser.selected!! }
        assertTrue(window.url.endsWith("/window"))
        main { window.view!!.evaluateJavascript("opener.postMessage('signed in', '*'); close()", null) }
        waitUntil("return") { browser.selected === tab && tab.title == "signed in" }
        assertEquals(1, main { browser.tabs.size })
    }

    @Test fun downloadsFinishCancelAndFail() {
        val browser = browser(node)
        val tab = visit(page("hidden"), browser)
        val downloads = browser.downloads
        script("document.cookie = 'pass=1; secure'", tab)

        main { tab.open(page("hidden", "/file")) }
        waitUntil("file") { downloads.items.firstOrNull()?.state == DownloadItem.State.Done }
        val file = main { downloads.items[0].file!! }
        assertEquals(20L shl 20, file.length())
        assertEquals("_report.bin", file.name)
        assertTrue(file.canonicalPath.startsWith(File(folder, "Downloads").canonicalPath))

        main { tab.open(page("hidden", "/slow")) }
        waitUntil("slow start") { downloads.items.size == 2 && downloads.items[0].fraction >= 0 || downloads.items.size == 2 && downloads.items[0].name == "slow.bin" }
        main { downloads.cancel(downloads.items[0]) }
        assertEquals(DownloadItem.State.Cancelled, main { downloads.items[0].state })

        main { tab.open(page("hidden", "/cut")) }
        waitUntil("cut") { downloads.items.size == 3 && downloads.items[0].state == DownloadItem.State.Failed }
        waitUntil("unfinished files must not stay") { File(folder, "Downloads").list()!!.size == 1 }
        assertNull(main { "${tab.url} ${tab.view?.url} ${downloads.items.map { it.name to it.state }}" }, main { tab.problem })

        // A file that the page makes by itself.
        script("""
            const link = document.body.appendChild(document.createElement('a'))
            link.href = URL.createObjectURL(new Blob(['x'.repeat(300000)], {type: 'text/plain'}))
            link.download = 'заметка.txt'
            link.click()""", tab)
        waitUntil("page file") { downloads.items.size == 4 && downloads.items[0].state == DownloadItem.State.Done }
        assertEquals("заметка.txt", main { downloads.items[0].name })
        assertEquals(300000L, main { downloads.items[0].file!!.length() })

        var copied: Boolean? = null
        main { downloads.copyToPhone(downloads.items[0]) { copied = it } }
        waitUntil("copy") { copied != null }
        assertEquals(true, copied)
        // After a restart the finished files are still there.
        assertEquals(2, main { Downloads(activity, node, File(folder, "Downloads")).items.size })
    }

    @Test fun computerVersionIsAskedOpenly() {
        val tab = visit(page(near), browser(Route.Direct))
        val phone = script("return navigator.userAgent", tab)
        main { tab.toggleDesktop() }
        waitUntil("page") { !tab.isLoading && tab.progress == 1f }
        Thread.sleep(1000)
        val computer = script("return navigator.userAgent", tab)
        println("HUB agents: $phone | $computer")
        assertTrue("Mobile" in phone && "Mobile" !in computer && "wv" in computer)
    }

    @Test fun keyIsKeptEncrypted() {
        val preferences = activity.getSharedPreferences("test", 0)
        val box = KeyBox(preferences)
        assertTrue(box.write("тайна"))
        assertEquals("тайна", KeyBox(preferences).read())
        assertFalse(preferences.all.values.any { "тайна" in it.toString() })
        assertTrue(box.write(""))
        assertEquals("", box.read())
    }

    @Test fun profilesAreSupportedHere() = assertTrue(Profiles.supported)
}
