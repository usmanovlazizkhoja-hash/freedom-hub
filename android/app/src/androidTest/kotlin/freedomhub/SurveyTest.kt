package freedomhub

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import freedomhub.core.Browser
import freedomhub.core.Downloads
import freedomhub.core.Library
import freedomhub.core.Route
import freedomhub.core.Service
import freedomhub.core.Tab
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Opens every site of the catalogue as a phone and as a computer, takes a picture and writes down who asks for
 * an app. It is a survey and not a check: sites change and treat a data centre differently. Run by hand only.
 */
@RunWith(AndroidJUnit4::class)
class SurveyTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: MainActivity

    @Before fun setUp() {
        assumeTrue("only by hand", InstrumentationRegistry.getArguments().getString("survey") == "yes")
        ActivityScenario.launch(MainActivity::class.java).onActivity { activity = it }
    }

    private fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        runner.runOnMainSync { result = runCatching(action) }
        return result!!.getOrThrow()
    }

    private fun ask(code: String, view: WebView?): String {
        if (view == null) return "no page"
        main { view.evaluateJavascript(
            "window.hubAnswer = null; (async () => { $code })().then((x) => hubAnswer = String(x), (e) => hubAnswer = 'error ' + e)", null) }
        var answer: String? = null
        for (attempt in 1..60) {
            main { view.evaluateJavascript("window.hubAnswer") { if (it != "null") answer = it } }
            Thread.sleep(250)
            answer?.let { return JSONObject("{\"a\":$it}").getString("a") }
        }
        return "no answer"
    }

    private fun picture(name: String) {
        val screen = runner.uiAutomation.takeScreenshot() ?: return
        val small = Bitmap.createScaledBitmap(screen, screen.width / 2, screen.height / 2, true)
        val data = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 70, it) }.toByteArray()
        runner.uiAutomation.executeShellCommand("mkdir -p /sdcard/Pictures/hub").close()
        val pipes = runner.uiAutomation.executeShellCommandRw("dd of=/sdcard/Pictures/hub/site-$name.jpg")
        android.os.ParcelFileDescriptor.AutoCloseOutputStream(pipes[1]).use { it.write(data) }
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pipes[0]).use { it.readBytes() }
    }

    private fun survey(name: String, url: String, desktop: Boolean, also: (Tab) -> Unit = {}) {
        val folder = File(activity.cacheDir, UUID.randomUUID().toString())
        val browser = main {
            Browser(activity, Library(activity.browser.library.catalog, File(folder, "library.json")),
                Downloads(activity, Route.Direct, File(folder, "Downloads")), Route.Direct)
        }
        Thread.sleep(500)
        val tab = main {
            browser.open(url, Service.own(name, url).copy(desktop = desktop))
            browser.selected!!.also { tab -> tab.view?.let { activity.addContentView(it, ViewGroup.LayoutParams(-1, -1)) } }
        }
        Thread.sleep(14_000)
        println("HUB site $name: ${main { tab.problem }?.title.orEmpty()} ${ask(LOOK, main { tab.view })}")
        picture(name)
        also(tab)
        main { browser.closeAll() }
        folder.deleteRecursively()
    }

    @Test fun everySite() {
        for (service in activity.browser.library.catalog) for (desktop in listOf(false, true))
            runCatching { survey(service.id + if (desktop) "-computer" else "-phone", service.url, desktop) }
                .onFailure { println("HUB site ${service.id} failed: $it") }
    }

    /** Pages that may serve better than the present ones. */
    @Test fun candidates() {
        for ((name, url) in listOf("twitch" to "https://www.twitch.tv/", "twitch-live" to "https://www.twitch.tv/directory",
            "snapchat-web" to "https://web.snapchat.com/", "snapchat-spotlight" to "https://www.snapchat.com/spotlight",
            "spotify" to "https://open.spotify.com/", "soundcloud-song" to "https://soundcloud.com/forss/flickermood",
            "tiktok-login" to "https://www.tiktok.com/login"))
            for (desktop in listOf(false, true)) survey(name + if (desktop) "-computer" else "-phone", url, desktop)
    }

    /** What happens when a person presses "play" in Spotify, and what this window can do with protected music. */
    @Test fun spotify() {
        for (desktop in listOf(false, true)) {
            val name = if (desktop) "song-computer" else "song-phone"
            survey(name, "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT", desktop) { tab ->
                val view = main { tab.view }
                println("HUB media $name: " + ask("""
                    const access = navigator.requestMediaKeySystemAccess('com.widevine.alpha', [{initDataTypes: ['cenc'],
                        audioCapabilities: [{contentType: 'audio/mp4; codecs="mp4a.40.2"'}]}])
                    return await Promise.race([access.then(async (x) => 'keys ' + !!(await x.createMediaKeys()), (e) => 'refused ' + e.name),
                        new Promise((d) => setTimeout(() => d('waits for the person'), 6000))])""", view))
                println("HUB question $name: ${main { tab.question }?.title}")
                main { tab.answer(true) }
                println("HUB play $name: " + ask("""
                    const button = document.querySelector('[data-testid=play-button], button[aria-label^=Play], [data-testid*=play]')
                    if (button) button.click()
                    await new Promise((done) => setTimeout(done, 6000))
                    return button ? button.outerHTML.slice(0, 200) : 'no button'""", view))
                println("HUB after $name: ${main { tab.question }?.title} ${ask(LOOK, view)}")
                picture("$name-play")
            }
        }
    }

    private companion object {
        val LOOK = """
            const seen = (e) => { const r = e.getBoundingClientRect(); return r.width > 20 && r.height > 8 && r.bottom > 0 && r.top < innerHeight }
            const asks = [...document.querySelectorAll('a, button, [role=button], [role=dialog]')].filter((e) => {
                const link = e.href || '', text = e.innerText || ''
                return seen(e) && (/apps\.apple\.com|itunes\.apple|onelink|app\.link|smart\.link|play\.google\.com|^intent:|^market:/.test(link) ||
                    (text.length < 200 && /\b(open|get|use|install|download|continue|switch)\b.{0,20}\bapp\b|^install$|^get app$|app store/i.test(text)))
            }).map((e) => (e.innerText || e.getAttribute('aria-label') || 'picture').trim().replace(/\s+/g, ' ').slice(0, 60))
            return JSON.stringify({title: document.title.slice(0, 60), url: location.href.slice(0, 120), width: document.documentElement.scrollWidth,
                asks: [...new Set(asks)].slice(0, 6), text: (document.body?.innerText || '').trim().replace(/\s+/g, ' ').slice(0, 160)})
        """
    }
}
