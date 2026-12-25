package freedomhub.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import freedomhub.core.Address
import freedomhub.core.Browser
import freedomhub.core.Connection
import freedomhub.core.Folder
import freedomhub.core.Route
import freedomhub.core.Service

val webKeyboard = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, KeyboardType.Uri, ImeAction.Go)

@Composable
fun ScreenTitle(text: String, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp).height(56.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        action()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(browser: Browser, connection: Connection, play: (Game) -> Unit) {
    val library = browser.library
    val largeText = LocalDensity.current.fontScale > 1.5f
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var clearing by remember { mutableStateOf<Service?>(null) }
    var removing by remember { mutableStateOf<Service?>(null) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val go = {
        Address.page(query)?.let {
            query = ""
            focus.clearFocus() // otherwise the keyboard stays over the site
            browser.open(it)
        }
        Unit
    }
    val whole: (androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan) = { GridItemSpan(maxLineSpan) }

    // The place on the main screen is kept while a folder is open.
    val place = rememberLazyGridState()
    BackHandler(opened != null && !browser.isOpen) { opened = null }
    val name = opened
    if (name != null) LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val inside = library.folders.firstOrNull { it.name == name }?.services.orEmpty()
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ opened = null }, Modifier.testTag("close-folder")) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                ScreenTitle(name)
            }
        }
        if (inside.isEmpty()) item { Text("Здесь пока пусто.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(inside, { it.id }) { ServiceRow(browser, it, { clearing = it }, { removing = it }) }
    } else LazyVerticalGrid(
        GridCells.Adaptive(76.dp), state = place, contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = whole) {
            ScreenTitle("Freedom Hub") { IconButton({ adding = true }) { Icon(Icons.Default.Add, "Добавить сайт") } }
        }
        item(span = whole) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ConnectionBanner(connection)
                TextField(
                    query, { query = it }, Modifier.fillMaxWidth().testTag("search"),
                    placeholder = { Text("Сервис, адрес или запрос", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Default.Cancel, "Стереть") } },
                    singleLine = true, shape = RoundedCornerShape(18.dp),
                    keyboardOptions = webKeyboard, keyboardActions = KeyboardActions(onGo = { go() }),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer))
            }
        }
        if (query.isNotBlank()) {
            val found = library.services.filter { it.matches(query) }
            if (found.isEmpty()) item(span = whole) {
                Text("В каталоге такого сервиса нет.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(found, { "found-" + it.id }, span = { GridItemSpan(maxLineSpan) }) {
                ServiceRow(browser, it, { clearing = it }, { removing = it })
            }
            item(span = whole) {
                Row(Modifier.fillMaxWidth().card().clickable(onClick = go).padding(16.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Icon(Icons.Default.ArrowOutward, null, tint = MaterialTheme.colorScheme.primary)
                    Text(if (Address.site(query) == null) "Искать в интернете" else "Открыть этот адрес",
                        color = MaterialTheme.colorScheme.primary)
                }
            }
            return@LazyVerticalGrid
        }
        val favorites = library.favorites
        if (favorites.isNotEmpty()) {
            item(span = whole) { Heading("Избранное") }
            items(favorites, { "star-" + it.id }) { service ->
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.animateItem()) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .combinedClickable(onLongClickLabel = "Действия", onLongClick = { menu = true }) { browser.open(service) }
                            .padding(vertical = 4.dp),
                        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
                    ) {
                        ServiceTile(service, 62.dp)
                        Text(service.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                    DropdownMenu(menu, { menu = false }) {
                        val close = { menu = false }
                        if (favorites.first() != service) Item("Левее") { close(); library.moveFavorite(service, -1) }
                        if (favorites.last() != service) Item("Правее") { close(); library.moveFavorite(service, 1) }
                        ServiceMenu(browser, service, close, { clearing = it }, { removing = it })
                    }
                }
            }
        }
        item(span = whole) { Studio(play) }
        item(span = whole) { Heading("Папки") }
        // Two folders in a row on a phone, one when the letters are very large or the screen is very narrow.
        items(library.folders, { "folder-" + it.name }, span = { GridItemSpan(if (maxLineSpan < 4 || largeText) maxLineSpan else 2) }) {
            FolderCard(it) { opened = it.name }
        }
    }

    if (adding) AddSite(browser) { adding = false }
    clearing?.let { service -> AskToClear(service, { clearing = null }) { browser.clear(service) } }
    removing?.let { service ->
        Ask("Удалить «${service.name}»?", "Удалятся сам сайт из каталога, вход на нём и его история.", "Удалить",
            close = { removing = null }) { browser.remove(service) }
    }
}

@Composable
fun AskToClear(service: Service, close: () -> Unit, action: () -> Unit) =
    Ask("Выйти из «${service.name}»?", "Вход и сохранённые данные этого сайта удалятся. Другие сервисы не изменятся.",
        "Выйти и очистить", close = close, action = action)

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(top = 12.dp).semantics { heading() },
    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)

@Composable
fun Item(text: String, risky: Boolean = false, action: () -> Unit) =
    DropdownMenuItem({ Text(text, color = if (risky) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }, action)

@Composable
private fun ServiceMenu(browser: Browser, service: Service, close: () -> Unit, clear: (Service) -> Unit, remove: (Service) -> Unit) {
    Item(if (browser.library.isFavorite(service)) "Убрать из избранного" else "В избранное") {
        close()
        browser.library.toggleFavorite(service)
    }
    Item("Выйти и очистить данные", risky = true) { close(); clear(service) }
    service.note?.let {
        Text(it, Modifier.padding(12.dp, 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (service.isOwn) Item("Удалить сайт", risky = true) { close(); remove(service) }
}

/** The first icons of a folder, its name and how much is inside. */
@Composable
private fun FolderCard(folder: Folder, open: () -> Unit) = Column(
    Modifier.fillMaxWidth().card().clickable(onClick = open).testTag("folder-" + folder.name).padding(14.dp),
    Arrangement.spacedBy(10.dp),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { folder.services.take(4).forEach { ServiceTile(it, 30.dp) } }
    Column {
        Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text("Сервисов: ${folder.services.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ServiceRow(browser: Browser, service: Service, clear: (Service) -> Unit, remove: (Service) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().card(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable { browser.open(service) }.testTag("open-" + service.id).padding(14.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            ServiceTile(service)
            Column(Modifier.weight(1f)) {
                Text(service.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(service.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (service.status == Service.Status.Limited) {
                    Text(service.status.title, style = MaterialTheme.typography.labelMedium, color = LocalSigns.current.caution)
                }
            }
        }
        Box(Modifier.padding(end = 6.dp)) {
            IconButton({ menu = true }) {
                Icon(Icons.Default.MoreHoriz, "Действия: ${service.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(menu, { menu = false }) { ServiceMenu(browser, service, { menu = false }, clear, remove) }
        }
    }
}

@Composable
private fun ConnectionBanner(connection: Connection) {
    val signs = LocalSigns.current
    when {
        !connection.isOnline -> Line("Нет интернета", Icons.Default.WifiOff, signs.bad)
        connection.route == Route.Blocked -> Line("Сервер включён, но не настроен. Сайты не откроются.", Icons.Default.Warning, signs.bad)
        connection.route is Route.Node -> when (connection.nodeState) {
            Connection.NodeState.Works -> Line("Мой сервер работает", Icons.Default.Shield, signs.good)
            Connection.NodeState.Failed -> Line("Сервер не отвечает. Сайты не откроются.", Icons.Default.Warning, signs.bad)
            else -> Line("Проверяю сервер", Icons.Default.Shield, MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Line(text: String, icon: ImageVector, color: Color) =
    Row(Modifier.fillMaxWidth().card().padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(icon, null, tint = color)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }

@Composable
private fun AddSite(browser: Browser, close: () -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val url = Address.site(address)
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Новый сайт") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(address, { address = it }, label = { Text("Адрес, например site.com") }, singleLine = true,
                    keyboardOptions = webKeyboard.copy(imeAction = ImeAction.Next))
                OutlinedTextField(name, { name = it }, label = { Text("Название (не обязательно)") }, singleLine = true)
                Text(if (address.isNotEmpty() && url == null) "Такой адрес не подойдёт. Проверьте, нет ли лишних пробелов."
                    else "У сайта будет свой отдельный вход.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton({ if (url != null) { browser.library.addOwn(name, url); close() } }, enabled = url != null) { Text("Добавить") }
        },
        dismissButton = { TextButton(close) { Text("Отмена") } })
}
