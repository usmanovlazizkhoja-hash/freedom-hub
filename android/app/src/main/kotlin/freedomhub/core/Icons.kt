package freedomhub.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import androidx.compose.runtime.mutableStateMapOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.Executors

/**
 * The sites' own icons, taken from the sites themselves like in any browser. They are not part of the app.
 * A site that does not open gives no icon: then it is taken from the page of its app in the App Store.
 * While there is no icon at all, the tile shows a letter.
 */
class Icons(private val route: Route, private val folder: File, private val agent: String = "") {
    private val pictures = mutableStateMapOf<String, Bitmap>()
    private val http = Http(route, silence = 15_000)
    private val workers = Executors.newFixedThreadPool(8)
    private val main = Handler(Looper.getMainLooper())
    private val asked = mutableSetOf<String>()

    init {
        folder.listFiles()?.forEach { file -> BitmapFactory.decodeFile(file.path)?.let { pictures[file.nameWithoutExtension] = it } }
    }

    operator fun get(service: Service): Bitmap? = pictures[service.id]

    /** Asks each site for its icon, once a month. The request carries no sign-in and goes the same way as the pages. */
    fun refresh(services: List<Service>) {
        if (route == Route.Blocked) return
        val old = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
        val wanted = services.filter { file(it).lastModified() < old && asked.add(it.id) }
        // One request to Apple for all of them, made when the first site stays closed.
        val store by lazy { storeIcons(wanted.mapNotNull { it.appStore }) }
        for (service in wanted) workers.execute {
            // A site may answer with a sign-in page of another one: Instagram did with Facebook's, and showed its icon.
            var reached = true
            val answer = try { load(service.url, 1 shl 20, startIsEnough = true) } catch (_: IOException) { reached = false; null }
            val (page, html) = answer?.takeIf { service.owns(it.first) }?.let { it.first to it.second.decodeToString() } ?: (service.url to "")
            // A site that cannot be reached has no icon to offer either.
            val own = if (reached) best(candidates(html, page)) else null
            keep(own ?: store[service.appStore]?.let { best(listOf(it)) }, service)
        }
    }

    /** An opened page knows its icons for sure, even when the site turns away the request above. */
    fun learn(view: WebView, service: Service) {
        val page = view.url ?: return
        if (service.id == Service.web.id || service.id in pictures || !service.owns(page)) return
        view.evaluateJavascript("[...document.querySelectorAll('link[rel*=icon]')].map((x) => x.outerHTML).join('')") { text ->
            val tags = runCatching { JSONArray("[$text]").getString(0) }.getOrDefault("")
            workers.execute { keep(best(candidates(tags, page)), service) }
        }
    }

    fun forget(service: Service) {
        pictures.remove(service.id)
        file(service).delete()
    }

    private fun file(service: Service) = File(folder, service.id + ".png")

    private fun keep(picture: Bitmap?, service: Service) {
        if (picture == null) return
        folder.mkdirs()
        val file = file(service)
        val written = runCatching { file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }.getOrDefault(false)
        if (!written) file.delete()
        main.post { pictures[service.id] = picture }
    }

    /** The first address that gives a real picture. */
    private fun best(addresses: List<String>): Bitmap? = addresses.take(6).firstNotNullOfOrNull { address ->
        read(address, 2 shl 20)?.second?.let { data ->
            // A huge picture could take all the memory, so its size is looked at first.
            val about = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, about)
            if (minOf(about.outWidth, about.outHeight) !in 32..2048) null
            else BitmapFactory.decodeByteArray(data, 0, data.size)?.let { Bitmap.createScaledBitmap(it, 180, 180, true) }
        }
    }

    private fun read(address: String, limit: Int): Pair<String, ByteArray>? =
        try { load(address, limit) } catch (_: IOException) { null }

    /** `null` when the site answers with something else; an exception when it does not answer. */
    private fun load(address: String, limit: Int, startIsEnough: Boolean = false): Pair<String, ByteArray>? =
        http.get(address) { if (agent.isEmpty()) emptyMap() else mapOf("User-Agent" to agent) }.use { answer ->
            if (answer.code != 200) return null
            val data = ByteArrayOutputStream()
            val buffer = ByteArray(1 shl 14)
            while (true) {
                val count = answer.body.read(buffer)
                if (count < 0) break
                data.write(buffer, 0, count)
                // A page names its icons at the start, and whole pages of several sites would not fit into a small memory.
                if (data.size() > limit) if (startIsEnough) break else return null
            }
            answer.url to data.toByteArray()
        }

    /** Addresses of the app icons, asked with one request to Apple. */
    private fun storeIcons(numbers: List<Long>): Map<Long, String> {
        if (numbers.isEmpty()) return emptyMap()
        val answer = read("https://itunes.apple.com/lookup?id=" + numbers.joinToString(","), 4 shl 20) ?: return emptyMap()
        return storeIcons(answer.second.decodeToString())
    }

    companion object {
        fun storeIcons(answer: String): Map<Long, String> = runCatching {
            JSONObject(answer).getJSONArray("results").objects().mapNotNull { app ->
                val icon = app.optString("artworkUrl512").takeIf { it.startsWith("https://") } ?: return@mapNotNull null
                app.getLong("trackId") to icon
            }.toMap()
        }.getOrDefault(emptyMap())

        private val tag = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)

        /** Icons named by the page, the largest first, then the two usual places. */
        fun candidates(html: String, page: String): List<String> {
            fun value(name: String, tag: String) =
                Regex("\\b$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE).find(tag)
                    ?.groups?.drop(1)?.firstNotNullOfOrNull { it?.value }
            fun full(address: String) = runCatching { URI(page).resolve(address).toString() }.getOrNull()?.takeIf { it.startsWith("https://") }
            val named = tag.findAll(html).mapNotNull { found ->
                val rel = value("rel", found.value)?.lowercase() ?: return@mapNotNull null
                val address = value("href", found.value)?.replace("&amp;", "&") ?: return@mapNotNull null
                if ("icon" !in rel || "mask" in rel || ".svg" in address.lowercase() || value("type", found.value)?.contains("svg") == true) return@mapNotNull null
                val size = value("sizes", found.value)?.takeWhile(Char::isDigit)?.toIntOrNull() ?: if ("apple" in rel) 180 else 16
                full(address)?.let { it to size }
            }.toList()
            return (named.sortedByDescending { it.second }.map { it.first } +
                listOfNotNull(full("/apple-touch-icon.png"), full("/favicon.ico"))).distinct()
        }
    }
}
