package freedomhub.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

data class Visit(val id: String, val title: String, val url: String, val serviceID: String, val time: Long)

data class Folder(val name: String, val services: List<Service>)

data class SavedTab(val serviceID: String, val url: String)

/**
 * Everything the app remembers by itself: favourites, own sites, history and open tabs.
 * It stays in one file inside the app. Used only from the main thread.
 */
class Library(
    val catalog: List<Service>, private val file: File,
    /** Runs its action a moment later. By default there is no wait. */
    private val later: (Runnable) -> Unit = { it.run() },
) {
    private data class Content(
        val favorites: List<String> = listOf("instagram", "facebook", "youtube", "tiktok", "telegram"),
        val own: List<Service> = emptyList(),
        val history: List<Visit> = emptyList(),
        val tabs: List<SavedTab> = emptyList(),
        /** Favourites that a new version has already offered. Absent in files of 0.3.0 and older. */
        val offered: List<String> = NEW_FAVORITES,
    )

    private var content by mutableStateOf(load())
    private var isWaiting = false

    /** Set when the last save failed, so that the person is not left thinking it worked. */
    var saveFailed by mutableStateOf(false)
        private set

    val services: List<Service> get() = content.own + catalog
    val history: List<Visit> get() = content.history
    val savedTabs: List<SavedTab> get() = content.tabs
    val favorites: List<Service> get() = content.favorites.mapNotNull(::service)

    /** The popular services first, then a folder for every category, and the person's own sites at the end. */
    val folders: List<Folder> get() = listOf(Folder("Популярное", catalog.filter { it.popular })) +
        (catalog + content.own).groupBy { it.category }.map { (name, inside) -> Folder(name, inside) }

    fun service(id: String): Service? =
        if (id == Service.web.id) Service.web else services.firstOrNull { it.id == id }

    /** The service whose sign-in should be used for an address typed by hand. */
    fun serviceFor(url: String): Service = services.firstOrNull { it.owns(url) } ?: Service.web

    fun isFavorite(service: Service): Boolean = service.id in content.favorites

    fun toggleFavorite(service: Service) = change {
        copy(favorites = if (service.id in favorites) favorites - service.id else favorites + service.id)
    }

    fun moveFavorite(service: Service, step: Int) {
        // Work on visible favourites, so that a hidden leftover id cannot swallow a move.
        val ids = favorites.map { it.id }.toMutableList()
        val from = ids.indexOf(service.id)
        if (from < 0 || from + step !in ids.indices) return
        ids.add(from + step, ids.removeAt(from))
        change { copy(favorites = ids) }
    }

    fun addOwn(name: String, url: String): Service {
        val service = Service.own(name.trim().ifEmpty { Address.displayHost(url) }, url)
        change { copy(own = own + service) }
        return service
    }

    fun removeOwn(service: Service) = change {
        copy(own = own.filter { it.id != service.id }, favorites = favorites - service.id,
            history = history.filter { it.serviceID != service.id })
    }

    fun record(title: String, url: String, service: Service, time: Long = System.currentTimeMillis()) {
        if (!Address.isWeb(url)) return
        val name = title.ifEmpty { Address.displayHost(url) }
        val last = content.history.firstOrNull()
        val visits = if (last != null && last.url == url && last.serviceID == service.id) {
            listOf(last.copy(title = name, time = time)) + content.history.drop(1)
        } else {
            (listOf(Visit(UUID.randomUUID().toString(), name, url, service.id, time)) + content.history).take(HISTORY_LIMIT)
        }
        change(soon = true) { copy(history = visits) }
    }

    fun removeVisit(id: String) = change { copy(history = history.filter { it.id != id }) }

    fun clearHistory() = change { copy(history = emptyList()) }

    fun saveTabs(tabs: List<SavedTab>) {
        if (tabs != content.tabs) change(soon = true) { copy(tabs = tabs) }
    }

    /** Pages may change their address several times a second, so such changes are written together. */
    private fun change(soon: Boolean = false, edit: Content.() -> Content) {
        content = content.edit()
        if (!soon) return save()
        if (isWaiting) return
        isWaiting = true
        later { flush() }
    }

    /** Writes what is still waiting, for example before the app leaves the screen. */
    fun flush() { if (isWaiting) save() }

    private fun save() {
        isWaiting = false
        saveFailed = try {
            write(content)
            false
        } catch (_: IOException) {
            true
        }
    }

    private fun write(content: Content) {
        val json = JSONObject()
            .put("favorites", JSONArray(content.favorites))
            .put("own", JSONArray(content.own.map { it.toJson() }))
            .put("history", JSONArray(content.history.map {
                JSONObject().put("id", it.id).put("title", it.title).put("url", it.url)
                    .put("service", it.serviceID).put("time", it.time)
            }))
            .put("offered", JSONArray(content.offered))
            .put("tabs", JSONArray(content.tabs.map { JSONObject().put("service", it.serviceID).put("url", it.url) }))
        file.parentFile?.mkdirs()
        // First a complete new file, then a swap: a sudden stop never leaves half a library.
        val fresh = File(file.path + ".new")
        FileOutputStream(fresh).use {
            it.write(json.toString().toByteArray())
            it.fd.sync()
        }
        if (!fresh.renameTo(file)) throw IOException("cannot replace the library")
    }

    private fun load(): Content {
        if (!file.exists()) return Content()
        return try {
            val json = JSONObject(file.readText())
            val favorites = json.getJSONArray("favorites")
            Content(
                List(favorites.length()) { favorites.getString(it) },
                json.getJSONArray("own").objects().map(Service::fromJson),
                json.getJSONArray("history").objects().map {
                    Visit(it.getString("id"), it.getString("title"), it.getString("url"), it.getString("service"), it.getLong("time"))
                },
                json.getJSONArray("tabs").objects().map { SavedTab(it.getString("service"), it.getString("url")) },
                json.optJSONArray("offered")?.let { offered -> List(offered.length()) { offered.getString(it) } } ?: emptyList(),
            ).withNewFavorites()
        } catch (_: JSONException) {
            aside()
        } catch (_: IOException) {
            aside()
        } catch (_: NoSuchElementException) {
            aside()
        }
    }

    private fun Content.withNewFavorites(): Content {
        val new = NEW_FAVORITES - offered.toSet()
        if (new.isEmpty()) return this
        val place = minOf(3, favorites.size)
        return copy(favorites = favorites.take(place) + (new - favorites.toSet()) + favorites.drop(place), offered = offered + new)
    }

    /** Keeps the unreadable file instead of overwriting it with the next save. */
    private fun aside(): Content {
        file.renameTo(File(file.parentFile, "library-damaged.json"))
        return Content()
    }

    companion object {
        const val HISTORY_LIMIT = 1000

        /** Put among the favourites once after an update. Whoever removes them does not get them back. */
        private val NEW_FAVORITES = listOf("tiktok")
    }
}
