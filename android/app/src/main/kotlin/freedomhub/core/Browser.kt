package freedomhub.core

import android.content.Context
import android.webkit.WebSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** All open tabs. Used only from the main thread. */
class Browser(
    val context: Context, val library: Library, val downloads: Downloads, val route: Route,
    val icons: Icons = Icons(route, File(context.cacheDir, "site-icons"), WebSettings.getDefaultUserAgent(context)),
) {
    private val list = mutableStateListOf<Tab>()
    val tabs: List<Tab> get() = list
    var selected by mutableStateOf<Tab?>(null)
        private set
    /** The browser covers the rest of the app while this is true. */
    var isOpen by mutableStateOf(false)
    var limitReached by mutableStateOf(false)

    /** `null` until the route is set; `false` means that no page may be loaded. */
    var ready by mutableStateOf<Boolean?>(null)
        private set
    val usesNode: Boolean get() = route != Route.Direct

    init {
        library.savedTabs.take(TAB_LIMIT).forEach { saved ->
            library.service(saved.serviceID)?.let { list += Tab(it, saved.url, this) }
        }
        Profiles.forgetAllExcept(library.services + Service.web)
        Route.apply(route) { set ->
            ready = set
            selected?.start()
        }
    }

    /** Returns to the service's tab if there is one, otherwise opens a new one. */
    fun open(service: Service) {
        val tab = tabs.filter { it.service.id == service.id }.maxByOrNull { it.lastUsed }
        if (tab != null) select(tab) else open(service.url, service)
    }

    fun open(url: String, service: Service? = null) {
        if (tabs.size >= TAB_LIMIT) {
            limitReached = true
            return
        }
        val tab = Tab(service ?: library.serviceFor(url), url, this)
        list += tab
        select(tab)
    }

    /** An address typed while a tab is open stays in it, unless it belongs to another service. */
    fun go(url: String, from: Tab) {
        if (library.serviceFor(url).id == from.service.id) from.open(url) else open(url)
    }

    fun select(tab: Tab) {
        tab.lastUsed = System.nanoTime()
        selected?.takeIf { it !== tab }?.pause()
        selected = tab
        isOpen = true
        tab.start()
        tab.resume()
        rest()
        tabsChanged()
    }

    fun close(tab: Tab) {
        val wasSelected = selected === tab
        tab.sleep()
        list.remove(tab)
        if (wasSelected) {
            selected = null
            // A closed sign-in window gives way to the page that opened it.
            val opener = tab.opener?.takeIf { it in list }
            if (opener != null && isOpen) select(opener) else isOpen = false
        }
        tabsChanged()
    }

    fun closeAll() {
        tabs.forEach { it.sleep() }
        list.clear()
        selected = null
        isOpen = false
        tabsChanged()
    }

    internal fun openPopup(parent: Tab): Tab? {
        if (tabs.size >= TAB_LIMIT) {
            limitReached = true
            return null
        }
        val tab = Tab(parent.service, parent.url, this, parent)
        if (tab.wake() == null) return null
        list += tab
        select(tab)
        return tab
    }

    /** Signs out of one service: closes its tabs first, so that they cannot write the data back. */
    fun clear(service: Service, done: () -> Unit = {}) {
        tabs.filter { it.service.id == service.id }.forEach { it.forget() }
        Profiles.clear(service, done)
    }

    fun clearEverything() {
        closeAll()
        (library.services + Service.web).forEach { Profiles.clear(it) {} }
        library.clearHistory()
    }

    fun remove(service: Service) {
        clear(service)
        icons.forget(service)
        library.removeOwn(service)
    }

    fun freeMemory() = tabs.filter { it !== selected }.forEach { it.sleep() }

    fun pause() {
        tabs.forEach { it.pause() }
        Profiles.flush()
    }

    fun resume() {
        if (isOpen) selected?.resume()
    }

    fun destroy() = tabs.forEach { it.sleep() }

    internal fun tabsChanged() = library.saveTabs(tabs.map { SavedTab(it.service.id, it.url) })

    private fun rest() = tabs.filter { it.view != null && it !== selected }
        .sortedByDescending { it.lastUsed }
        .drop(AWAKE_LIMIT - 1)
        .forEach { it.sleep() }

    companion object {
        const val TAB_LIMIT = 8

        /** Only the most recent tabs stay loaded, so that the phone does not run out of memory. */
        const val AWAKE_LIMIT = 4
    }
}
