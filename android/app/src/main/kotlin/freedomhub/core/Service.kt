package freedomhub.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A website shown in the catalogue. Each one keeps its sign-in in its own browser profile. */
data class Service(
    val id: String,
    val name: String,
    val url: String,
    val category: String,
    val summary: String,
    /** Six hex digits, without "#". */
    val color: String,
    /** Domains that belong to the service, without "www.". */
    val hosts: List<String>,
    /** Name of the browser profile. */
    val storeID: String,
    /** Ask the site for its computer version. */
    val desktop: Boolean,
    val status: Status,
    /** Where the service is closed, or where it does not serve people itself. */
    val note: String? = null,
    /** The number of the service's app in the App Store, whose icon helps when the site itself does not open. */
    val appStore: Long? = null,
    /** Shown in the first folder too. */
    val popular: Boolean = false,
) {
    enum class Status(val title: String) {
        Works("Работает"), Limited("Есть ограничения"), Testing("Проверяется")
    }

    val isOwn: Boolean get() = category == OWN

    /** A service of the catalogue, not a site that the person typed or added. */
    val isKnown: Boolean get() = appStore != null

    fun owns(url: String): Boolean {
        val host = Address.host(url) ?: return false
        return hosts.any { host == it || host.endsWith(".$it") }
    }

    fun matches(query: String): Boolean =
        query.isBlank() || (listOf(name, id, summary) + hosts).any { it.contains(query.trim(), ignoreCase = true) }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("url", url).put("category", category).put("summary", summary)
        .put("color", color).put("hosts", JSONArray(hosts)).put("storeID", storeID).put("desktop", desktop)
        .put("status", status.name.lowercase()).putOpt("note", note).putOpt("appStore", appStore)

    companion object {
        const val OWN = "Мои сайты"

        /** Everything opened from the address bar that is not in the catalogue shares this profile. */
        val web = Service("web", "Интернет", "https://duckduckgo.com/", "", "", "475569", emptyList(),
            "6C2B0B5E-3C0E-4B52-9C1D-5B0C0A7E1F01", false, Status.Testing)

        fun own(name: String, url: String): Service {
            val store = UUID.randomUUID().toString()
            val host = Address.displayHost(url)
            return Service("own-$store", name, url, OWN, host, "0E7490", listOf(host), store, false, Status.Testing)
        }

        fun fromJson(json: JSONObject) = Service(
            json.getString("id"), json.getString("name"), json.getString("url"), json.getString("category"),
            json.getString("summary"), json.getString("color"),
            json.getJSONArray("hosts").let { list -> List(list.length()) { list.getString(it) } },
            json.getString("storeID"), json.getBoolean("desktop"),
            Status.entries.first { it.name.equals(json.getString("status"), ignoreCase = true) },
            json.optString("note").ifEmpty { null },
            json.optLong("appStore").takeIf { it != 0L }, json.optBoolean("popular"))

        fun catalog(json: String): List<Service> =
            JSONObject(json).getJSONArray("services").objects().map(::fromJson)
    }
}

internal fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
