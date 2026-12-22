package freedomhub.core

import android.util.Base64
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Receives files that a page makes by itself ("blob:" addresses): only the page can read them, so it is asked
 * to send the content. A page cannot use this without being asked: each file has its own secret word.
 */
class PageFiles private constructor(private val view: WebView, private val downloads: Downloads) {
    private class Waiting(val type: String?) {
        val bytes = ByteArrayOutputStream()
    }

    private val waiting = mutableMapOf<String, Waiting>()

    fun take(address: String, type: String?) {
        val word = UUID.randomUUID().toString()
        waiting[word] = Waiting(type)
        view.evaluateJavascript("""
            (async (address, word) => {
                const send = (more) => hubFiles.postMessage(JSON.stringify({ word, ...more }))
                try {
                    const link = [...document.querySelectorAll("a[download]")].find((a) => a.href === address)
                    const bytes = new Uint8Array(await (await fetch(address)).arrayBuffer())
                    if (bytes.length > $LIMIT) throw 0
                    for (let at = 0; at < bytes.length; at += $PART) {
                        let text = ""
                        const part = bytes.subarray(at, at + $PART)
                        for (let i = 0; i < part.length; i += 8192) text += String.fromCharCode(...part.subarray(i, i + 8192))
                        send({ part: btoa(text) })
                    }
                    send({ name: link ? link.download : "" })
                } catch { send({ failed: true }) }
            })(${JSONObject.quote(address)}, "$word")
        """.trimIndent(), null)
    }

    private fun receive(text: String) {
        val message = runCatching { JSONObject(text) }.getOrNull() ?: return
        val word = message.optString("word")
        val file = waiting[word] ?: return
        when {
            message.has("part") -> runCatching { file.bytes.write(Base64.decode(message.getString("part"), Base64.DEFAULT)) }
            message.has("name") -> {
                waiting.remove(word)
                downloads.start(file.bytes.toByteArray(), message.getString("name").ifEmpty { null }, file.type)
            }
            else -> waiting.remove(word)
        }
        if (file.bytes.size() > LIMIT) waiting.remove(word)
    }

    companion object {
        private const val LIMIT = 100 shl 20
        private const val PART = 3 * (64 shl 10)

        fun attach(view: WebView, downloads: Downloads): PageFiles? {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return null
            val files = PageFiles(view, downloads)
            WebViewCompat.addWebMessageListener(view, "hubFiles", setOf("*")) { _, message, _, _, _ ->
                message.data?.let(files::receive)
            }
            return files
        }
    }
}
