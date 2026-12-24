package freedomhub.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import freedomhub.core.Browser
import freedomhub.core.Connection
import freedomhub.core.Profiles

enum class Section(val title: String, val icon: ImageVector) {
    Home("Главная", Icons.Default.GridView), Tabs("Вкладки", Icons.Default.Tab), History("История", Icons.Default.History),
    Downloads("Загрузки", Icons.Default.Download), Settings("Настройки", Icons.Default.Settings)
}

@Composable
fun Root(browser: Browser, connection: Connection, theme: Theme, restart: () -> Unit, setTheme: (Theme) -> Unit) {
    var section by rememberSaveable { mutableStateOf(Section.Home) }
    var playing by rememberSaveable { mutableStateOf<Game?>(null) }
    var serverOpen by rememberSaveable { mutableStateOf(false) }
    fun show(next: Section) {
        section = next
        browser.isOpen = false
        browser.selected?.pause()
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).semantics { testTagsAsResourceId = true }) {
        if (!Profiles.supported) {
            Notice(Icons.Default.SystemUpdate, "Нужно обновить браузер Android",
                "Он пока не умеет держать входы на разные сайты отдельно. Обновите в Play Маркете приложение «Android System WebView» и Chrome, затем откройте Freedom Hub снова.",
                Modifier.systemBarsPadding())
            return@Box
        }
        val covered = playing != null || browser.isOpen && browser.selected != null
        Scaffold(
            // Under an open site the rest of the app must not be read aloud.
            modifier = if (covered) Modifier.clearAndSetSemantics {} else Modifier,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Section.entries.forEach { item ->
                        NavigationBarItem(
                            selected = section == item,
                            onClick = { section = item; serverOpen = false },
                            icon = {
                                BadgedBox({
                                    if (item == Section.Tabs && browser.tabs.isNotEmpty()) Badge { Text("${browser.tabs.size}") }
                                }) { Icon(item.icon, null) }
                            },
                            label = { Text(item.title, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) })
                    }
                }
            },
        ) { space ->
            Box(Modifier.padding(space)) {
                BackHandler(section != Section.Home && !covered) { section = Section.Home }
                when (section) {
                    Section.Home -> HomeScreen(browser, connection) { playing = it }
                    Section.Tabs -> TabsScreen(browser) { section = Section.Home }
                    Section.History -> HistoryScreen(browser)
                    Section.Downloads -> DownloadsScreen(browser.downloads)
                    Section.Settings -> SettingsScreen(browser, connection, theme, restart, serverOpen, { serverOpen = it }, setTheme)
                }
            }
        }
        AnimatedVisibility(browser.isOpen && browser.selected != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            browser.selected?.let { tab ->
                key(tab.id) { BrowserScreen(browser, tab, home = { show(Section.Home) }, tabs = { show(Section.Tabs) },
                    server = { serverOpen = true; show(Section.Settings) }) }
            }
        }
        playing?.let { GameScreen(it) { playing = null } }
        connection.offered?.let { code -> ConnectDialog(connection, code, restart) { connection.offered = null } }
        if (browser.limitReached) {
            val close = { browser.limitReached = false }
            AlertDialog(
                onDismissRequest = close,
                title = { Text("Открыто уже ${Browser.TAB_LIMIT} вкладок") },
                text = { Text("Закройте одну из них, чтобы открыть новую.") },
                confirmButton = { TextButton({ close(); show(Section.Tabs) }) { Text("Показать вкладки") } },
                dismissButton = { TextButton(close) { Text("Отмена") } })
        }
    }
}
