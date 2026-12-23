package freedomhub

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import freedomhub.core.Browser
import freedomhub.core.Downloads
import freedomhub.core.Library
import freedomhub.core.ServerCode
import freedomhub.core.Service
import freedomhub.ui.HubTheme
import freedomhub.ui.LocalIcons
import freedomhub.ui.Root
import freedomhub.ui.Theme
import freedomhub.ui.isDark
import java.io.File

class MainActivity : ComponentActivity() {
    lateinit var browser: Browser
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val connection = (application as HubApplication).connection
        val settings = getSharedPreferences("view", Context.MODE_PRIVATE)
        var theme by mutableStateOf(
            Theme.entries.firstOrNull { it.name == settings.getString("theme", null) } ?: Theme.Dark)
        val library = Library(Service.catalog(assets.open("catalog.json").reader().readText()), File(filesDir, "library.json")) {
            window.decorView.postDelayed(it, 1000)
        }
        browser = Browser(this, library, Downloads(applicationContext, connection.route), connection.route)
        connection.check()
        if (savedInstanceState == null) offerServer(intent)
        setContent {
            val dark = isDark(theme)
            LaunchedEffect(dark) {
                // Pages opened from now on learn which look the person prefers.
                setTheme(if (dark) R.style.Hub_Dark else R.style.Hub_Light)
                val bars = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(bars, bars)
            }
            LaunchedEffect(library.services.size) { browser.icons.refresh(library.services) }
            HubTheme(theme) {
                CompositionLocalProvider(LocalIcons provides browser.icons) {
                    Root(browser, connection, theme, restart = ::restart) {
                        theme = it
                        settings.edit { putString("theme", it.name) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        offerServer(intent)
    }

    private fun offerServer(intent: Intent) {
        val code = intent.dataString?.let(ServerCode::parse) ?: return
        (application as HubApplication).connection.offered = code
    }

    override fun onStart() {
        super.onStart()
        browser.resume()
    }

    override fun onStop() {
        browser.pause()
        browser.library.flush()
        super.onStop()
    }

    override fun onDestroy() {
        browser.destroy()
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) browser.freeMemory()
    }

    /** A new route works only in a new process: nothing may keep a connection on the old one. */
    private fun restart() {
        browser.pause()
        browser.library.flush()
        startActivity(Intent.makeRestartActivityTask(componentName))
        Runtime.getRuntime().exit(0)
    }
}
