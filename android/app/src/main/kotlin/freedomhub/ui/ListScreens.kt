package freedomhub.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import freedomhub.core.Address
import freedomhub.core.Browser
import freedomhub.core.DownloadItem
import freedomhub.core.Downloads
import freedomhub.core.Service
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val russian = Locale.forLanguageTag("ru")

@Composable
private fun ListScreen(title: String, action: @Composable () -> Unit = {}, content: @Composable () -> Unit) =
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 8.dp)) {
        ScreenTitle(title, action)
        content()
    }

private val gaps = PaddingValues(top = 8.dp, bottom = 24.dp)

@Composable
fun TabsScreen(browser: Browser, home: () -> Unit) =
    ListScreen("Вкладки", { if (browser.tabs.isNotEmpty()) TextButton(browser::closeAll) { Text("Закрыть все") } }) {
        if (browser.tabs.isEmpty()) {
            Notice(Icons.Default.Tab, "Вкладок пока нет", "Откройте любой сервис, и он появится здесь.") { Button(home) { Text("К сервисам") } }
        } else LazyColumn(contentPadding = gaps, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(browser.tabs, { it.id }) { tab ->
                Row(Modifier.animateItem().fillMaxWidth().card().clickable { browser.select(tab) }.padding(12.dp, 10.dp, 4.dp, 10.dp),
                    Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    ServiceTile(tab.service, 44.dp)
                    Column(Modifier.weight(1f)) {
                        Text(tab.title.ifEmpty { tab.service.name }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Small(Address.displayHost(tab.url))
                    }
                    IconButton({ browser.close(tab) }) { Icon(Icons.Default.Close, "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }

@Composable
fun HistoryScreen(browser: Browser) {
    val library = browser.library
    var query by rememberSaveable { mutableStateOf("") }
    var clearing by remember { mutableStateOf(false) }
    ListScreen("История", { if (library.history.isNotEmpty()) TextButton({ clearing = true }) { Text("Очистить") } }) {
        if (library.history.isEmpty()) {
            Notice(Icons.Default.History, "История пуста", "Она хранится только на этом телефоне.")
            return@ListScreen
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Поиск в истории") },
            leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp))
        val day = remember { SimpleDateFormat("d MMMM", russian) }
        val hour = remember { SimpleDateFormat("HH:mm", russian) }
        val days = remember(library.history, query) {
            library.history.filter { it.title.contains(query.trim(), true) || it.url.contains(query.trim(), true) }
                .groupBy { day.format(Date(it.time)) }
        }
        if (days.isEmpty()) return@ListScreen Notice(Icons.Default.Search, "Ничего не нашлось", "Попробуйте другое слово.")
        LazyColumn(contentPadding = gaps, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            days.forEach { (name, visits) ->
                item("day-$name") {
                    Text(name, Modifier.padding(top = 10.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(visits, { it.id }) { visit ->
                    Row(Modifier.animateItem().fillMaxWidth().card()
                        .clickable { browser.open(visit.url, library.service(visit.serviceID) ?: Service.web) }
                        .padding(start = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(visit.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                            Small(Address.displayHost(visit.url) + " · " + hour.format(Date(visit.time)))
                        }
                        IconButton({ library.removeVisit(visit.id) }) {
                            Icon(Icons.Default.Close, "Удалить из истории", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (clearing) Ask("Удалить всю историю?", "Входы на сайты останутся.", "Удалить", { clearing = false }) { library.clearHistory() }
}

@Composable
fun DownloadsScreen(downloads: Downloads) = ListScreen("Загрузки") {
    val context = LocalContext.current
    if (downloads.items.isEmpty()) {
        return@ListScreen Notice(Icons.Default.Download, "Загрузок пока нет", "Файлы, которые вы скачаете с сайтов, появятся здесь.")
    }
    LazyColumn(contentPadding = gaps, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(downloads.items, { it.id }) { item ->
            Row(
                Modifier.animateItem().fillMaxWidth().card()
                    .clickable(item.state == DownloadItem.State.Done) { open(context, downloads, item) }
                    .padding(14.dp, 10.dp, 4.dp, 10.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                val (icon, color, status) = when (item.state) {
                    DownloadItem.State.Running -> Triple(Icons.Default.Download, MaterialTheme.colorScheme.primary, "Скачивается")
                    DownloadItem.State.Done -> Triple(Icons.AutoMirrored.Default.InsertDriveFile, MaterialTheme.colorScheme.primary, "Готово")
                    DownloadItem.State.Failed -> Triple(Icons.Default.Warning, LocalSigns.current.bad, "Не удалось скачать")
                    DownloadItem.State.Cancelled -> Triple(Icons.Default.Cancel, MaterialTheme.colorScheme.onSurfaceVariant, "Отменено")
                }
                Icon(icon, null, tint = color)
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                    if (item.state == DownloadItem.State.Running) {
                        if (item.fraction < 0) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else LinearProgressIndicator({ item.fraction }, Modifier.fillMaxWidth())
                    }
                    Small(status)
                }
                if (item.state == DownloadItem.State.Running) {
                    IconButton({ downloads.cancel(item) }) { Icon(Icons.Default.Close, "Отменить") }
                } else Box {
                    var menu by remember { mutableStateOf(false) }
                    val close = { menu = false }
                    IconButton({ menu = true }) { Icon(Icons.Default.MoreHoriz, "Действия: ${item.name}") }
                    DropdownMenu(menu, close) {
                        if (item.state == DownloadItem.State.Done) {
                            Item("Поделиться") { close(); share(context, downloads, item) }
                            Item("Сохранить в загрузки телефона") {
                                close()
                                downloads.copyToPhone(item) { done ->
                                    say(context, if (done) "Файл лежит в загрузках телефона" else "Не получилось сохранить. Проверьте свободное место.")
                                }
                            }
                        }
                        Item("Удалить", risky = true) { close(); downloads.remove(item) }
                    }
                }
            }
        }
    }
}

private fun open(context: Context, downloads: Downloads, item: DownloadItem) {
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(downloads.share(item) ?: return, downloads.type(item))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(view) }.onFailure { say(context, "На телефоне нет приложения для такого файла") }
}

private fun share(context: Context, downloads: Downloads, item: DownloadItem) {
    val file = downloads.share(item) ?: return
    val send = Intent(Intent.ACTION_SEND).setType(downloads.type(item)).putExtra(Intent.EXTRA_STREAM, file)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri(null, file)
    context.startActivity(Intent.createChooser(send, null))
}

private fun say(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

@Composable
fun Small(text: String) = Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis,
    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
