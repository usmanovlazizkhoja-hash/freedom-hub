package freedomhub.core

import java.net.IDN
import java.net.URLEncoder

object Address {
    private val parts = Regex("""^(https?)://([^/?#\\]*)([/?#].*)?$""", RegexOption.IGNORE_CASE)
    private val authority = Regex("""^(\[[0-9a-fA-F:.]+]|[^:\[\]@]+)(?::(\d{1,5}))?$""")

    /** Turns what a person typed into a page: an address if it looks like one, otherwise a search. */
    fun page(text: String): String? = text.trim().takeIf { it.isNotEmpty() }?.let { site(it) ?: search(it) }

    /** Only websites, always over https: "example.com" and "http://example.com" become "https://example.com". */
    fun site(text: String): String? {
        val typed = text.trim()
        if (typed.isEmpty() || typed.any(Char::isWhitespace)) return null
        val lower = typed.lowercase()
        val url = if (lower.startsWith("https://") || lower.startsWith("http://")) typed else "https://$typed"
        val (_, place, _) = parts.matchEntire(url)?.destructured ?: return null
        val (name, _) = authority.matchEntire(place)?.destructured ?: return null
        val host = ascii(name) ?: return null
        if (!host.contains('.') || host.startsWith('.') || host.endsWith('.') || host.contains("..")) return null
        return secured(url)
    }

    /** The https version of an address. A port written for http is useless for https, except a custom one. */
    fun secured(url: String): String? {
        val (scheme, place, rest) = parts.matchEntire(url)?.destructured ?: return null
        val (name, port) = authority.matchEntire(place)?.destructured ?: return null
        val useless = port.isEmpty() || port == "443" || (port == "80" && scheme.equals("http", ignoreCase = true))
        return "https://" + (ascii(name) ?: return null) + (if (useless) "" else ":$port") + rest
    }

    fun search(text: String): String =
        "https://duckduckgo.com/?q=" + URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    fun isWeb(url: String?): Boolean = url != null && parts.matches(url)

    /** Names in other alphabets come back as "xn--…", so that a look-alike letter cannot pass for a known site. */
    fun host(url: String?): String? {
        val (_, place, _) = parts.matchEntire(url ?: return null)?.destructured ?: return null
        return authority.matchEntire(place.substringAfterLast('@'))?.let { ascii(it.groupValues[1]) }
    }

    fun port(url: String): Int = parts.matchEntire(url)
        ?.let { authority.matchEntire(it.groupValues[2].substringAfterLast('@')) }?.groupValues?.get(2)?.toIntOrNull() ?: 443

    fun displayHost(url: String): String = host(url).orEmpty().removePrefix("www.")

    private fun ascii(name: String): String? =
        if (name.startsWith("[")) name.lowercase()
        else runCatching { IDN.toASCII(name, IDN.ALLOW_UNASSIGNED).lowercase() }.getOrNull()?.takeIf { it.isNotEmpty() }
}

/** What the browser does with a link. */
object LinkPolicy {
    enum class Decision { Open, Secure, AskToLeave, Ignore }

    fun decide(url: String, mainFrame: Boolean, tapped: Boolean): Decision =
        when (url.substringBefore(':', "").lowercase()) {
            "https", "about" -> Decision.Open
            // Parts of a page over http are stopped by Android itself.
            "http" -> if (mainFrame) Decision.Secure else Decision.Open
            // As a whole page these are used to fake a site under an empty address.
            "blob", "data" -> if (mainFrame && tapped) Decision.Ignore else Decision.Open
            "file", "content", "javascript", "" -> Decision.Ignore
            // tel:, mailto:, intent:// and so on: only after a tap, never by themselves.
            else -> if (tapped && mainFrame) Decision.AskToLeave else Decision.Ignore
        }

    /** The page of an app in a store. Sites send people there by themselves, away from what they came for. */
    fun isStore(url: String): Boolean = when (Address.host(url)) {
        "apps.apple.com", "itunes.apple.com" -> true
        "play.google.com" -> url.substringAfter("play.google.com").startsWith("/store")
        else -> url.startsWith("market:", ignoreCase = true)
    }

    /** Google refuses to sign people in inside embedded browsers. */
    fun isGoogleSignIn(url: String): Boolean = Address.host(url) in setOf("accounts.google.com", "accounts.youtube.com")
}
