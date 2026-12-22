package freedomhub.core

import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import java.net.URI
import java.net.URISyntaxException

/** Address of a Freedom Hub node. The key is kept separately, see [KeyBox]. */
data class NodeAddress(
    val host: String = "",
    val port: Int = 8443,
    val user: String = "",
    /** Off only for a test node at home: without it the key and site names travel in the open. */
    val encrypted: Boolean = true,
) {
    val isComplete: Boolean
        get() = host.isNotEmpty() && user.isNotEmpty() && port in 1..65535 && host.none { it in "/: " || it.isWhitespace() }
}

/**
 * Everything needed to connect a server, in one line of text: `freedomhub://server?host=…&port=…&user=…&key=…`.
 * The page in `server/` makes it.
 */
class ServerCode(val address: NodeAddress, val key: String) {
    companion object {
        fun parse(text: String): ServerCode? {
            val uri = try { URI(text.trim()) } catch (_: URISyntaxException) { return null }
            if (!uri.scheme.equals("freedomhub", ignoreCase = true) || uri.authority != "server") return null
            val values = uri.query.orEmpty().split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            // A code always means an encrypted connection: a stranger's link must not switch it off.
            val address = NodeAddress(values["host"].orEmpty(), values["port"]?.toIntOrNull() ?: 0, values["user"].orEmpty())
            val key = values["key"].orEmpty()
            return if (address.isComplete && key.isNotEmpty()) ServerCode(address, key) else null
        }
    }
}

/** How the app reaches the internet. It is chosen once, when the app starts, so that nothing keeps an old route. */
sealed interface Route {
    data object Direct : Route

    data class Node(val address: NodeAddress, val key: String) : Route {
        override fun toString() = "Node(${address.host})" // the key must not get into a log
    }

    /** A node is switched on but cannot be used. Nothing may be opened, least of all directly. */
    data object Blocked : Route

    companion object {
        fun resolve(enabled: Boolean, address: NodeAddress, key: String): Route = when {
            !enabled -> Direct
            !address.isComplete || key.isEmpty() -> Blocked
            else -> Node(address, key)
        }

        /** The realm that the node writes in its question for a key. */
        const val REALM = "Freedom Hub"

        /**
         * Video calls send packets around any proxy and show the real address to the other side,
         * so with a node they are switched off. Pages see a browser without calls.
         */
        val CALLS_OFF = """
            for (const name of ["RTCPeerConnection", "webkitRTCPeerConnection", "RTCDataChannel", "WebTransport"]) {
                try { Object.defineProperty(window, name, { value: undefined, writable: false, configurable: false }) } catch {}
            }
        """.trimIndent()

        /**
         * Sets the route for every page of the app. [done] gets false when this phone cannot keep it:
         * then no page may be loaded.
         */
        fun apply(route: Route, done: (Boolean) -> Unit) {
            val supported = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
            when (route) {
                Blocked -> done(false)
                Direct ->
                    if (supported) ProxyController.getInstance().clearProxyOverride(Runnable::run) { done(true) } else done(true)
                is Node -> {
                    if (!supported || !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return done(false)
                    val scheme = if (route.address.encrypted) "https" else "http"
                    // No addDirect(): without the node nothing opens. The implicit rules would let local names go around it.
                    val config = ProxyConfig.Builder()
                        .addProxyRule("$scheme://${route.address.host}:${route.address.port}")
                        .removeImplicitRules()
                        .build()
                    ProxyController.getInstance().setProxyOverride(config, Runnable::run) { done(true) }
                }
            }
        }
    }
}
