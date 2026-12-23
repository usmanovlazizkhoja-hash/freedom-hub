package freedomhub.ui

import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.view.ViewGroup
import android.webkit.WebChromeClient.FileChooserParams
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.LocalActivity
import freedomhub.core.Address
import freedomhub.core.Browser
import freedomhub.core.LinkPolicy
import freedomhub.core.Service
import freedomhub.core.Tab
import java.io.File

@Composable
fun BrowserScreen(browser: Browser, tab: Tab, home: () -> Unit, tabs: () -> Unit, server: () -> Unit) {
    var clearing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val leave = { url: String -> openOutside(context, url) }

    BackHandler {
        when {
            tab.fullscreen != null -> tab.endFullscreen()
            tab.canGoBack -> tab.back()
            tab.opener != null -> browser.close(tab)
            else -> home()
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding()) {
        TopBar(browser, tab)
        Box(Modifier.fillMaxWidth().height(3.dp)) {
            if (tab.isLoading) LinearProgressIndicator({ tab.progress }, Modifier.fillMaxWidth().height(3.dp), drawStopIndicator = {})
        }
        if (LinkPolicy.isGoogleSignIn(tab.url)) GoogleNote { leave(tab.service.url) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView({ FrameLayout(it) }, Modifier.fillMaxSize()) { box ->
                val page = tab.view
                if (page == null) box.removeAllViews() else if (page.parent !== box) {
                    (page.parent as? ViewGroup)?.removeView(page)
                    box.removeAllViews()
                    box.addView(page, FrameLayout.LayoutParams(-1, -1))
                }
            }
            if (tab.seemsClosed) {
                val name = tab.service.name
                Notice(Icons.Default.Warning, "$name не открылся",
                    "Похоже, он закрыт в вашей сети. Его открывает свой сервер в другой стране: подключите сервер в настройках, и $name будет открываться через него.",
                    Modifier.background(MaterialTheme.colorScheme.background).testTag("closed"), { ServiceTile(tab.service, 72.dp) }) {
                    Button(server) { Text("Мой сервер") }
                    TextButton({ tab.reload() }) { Text("Повторить") }
                }
            } else tab.problem?.let { problem ->
                Notice(Icons.Default.Warning, problem.title, problem.advice,
                    Modifier.background(MaterialTheme.colorScheme.background).testTag("problem")) {
                    Button({ tab.reload() }) { Text("Повторить") }
                    if (problem == Tab.Problem.NoEncryption || problem == Tab.Problem.Slow) TextButton({ leave(tab.url) }) { Text("Открыть в браузере") }
                }
            }
        }
        BottomBar(browser, tab, home, tabs, leave) { clearing = true }
    }
    tab.fullscreen?.let { video ->
        val window = LocalActivity.current?.window
        DisposableEffect(video) {
            val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
            onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
        }
        AndroidView({ FrameLayout(it) }, Modifier.fillMaxSize().background(Color.Black), onRelease = { it.removeAllViews() }) { box ->
            if (video.parent !== box) {
                (video.parent as? ViewGroup)?.removeView(video)
                box.removeAllViews()
                box.addView(video, FrameLayout.LayoutParams(-1, -1))
            }
        }
    }
    if (clearing) AskToClear(tab.service, { clearing = false }) { browser.clear(tab.service) }
    Questions(tab)
    Files(tab)
}

/** Opens the system's browser. */
fun openOutside(context: android.content.Context, url: String) {
    val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
        .setData(Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
}

@Composable
private fun TopBar(browser: Browser, tab: Tab) {
    var editing by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf(TextFieldValue()) }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(12.dp, 6.dp).clip(RoundedCornerShape(14.dp)).background(colors.surfaceContainer)
            .heightIn(min = 48.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (editing) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            BasicTextField(
                address, { address = it }, Modifier.weight(1f).padding(horizontal = 10.dp).focusRequester(focus).testTag("address"),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), singleLine = true,
                cursorBrush = SolidColor(colors.primary), keyboardOptions = webKeyboard,
                keyboardActions = KeyboardActions(onGo = {
                    editing = false
                    Address.page(address.text)?.let { browser.go(it, tab) }
                }))
            TextButton({ editing = false }) { Text("Отмена") }
        } else {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Изменить адрес") {
                    address = TextFieldValue(tab.url, TextRange(0, tab.url.length))
                    editing = true
                }.padding(10.dp, 8.dp),
                Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                if (tab.isSecure) Icon(Icons.Default.Lock, "Соединение защищено", Modifier.size(16.dp), LocalSigns.current.good)
                else if (!tab.isLoading) Icon(Icons.Default.Warning, "Соединение не защищено", Modifier.size(16.dp), LocalSigns.current.caution)
                // A long name is cut from the left: its end shows whose site it is.
                Text(Address.displayHost(tab.url), Modifier.weight(1f, fill = false).testTag("domain"), maxLines = 1,
                    overflow = TextOverflow.StartEllipsis, color = colors.onSurface)
                if (browser.usesNode) Icon(Icons.Default.Shield, "Через мой сервер", Modifier.size(16.dp), colors.onSurfaceVariant)
            }
            IconButton({ if (tab.isLoading) tab.stop() else tab.reload() }) {
                Icon(if (tab.isLoading) Icons.Default.Close else Icons.Default.Refresh, if (tab.isLoading) "Остановить" else "Обновить",
                    tint = colors.primary)
            }
        }
    }
}

@Composable
private fun GoogleNote(leave: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(12.dp, 0.dp, 12.dp, 6.dp).card().padding(14.dp, 10.dp)) {
        Text("Google не разрешает вход внутри таких приложений. YouTube можно смотреть без входа, а с аккаунтом лучше в обычном браузере.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        TextButton(leave) { Text("Открыть сервис в браузере") }
    }
}

@Composable
private fun BottomBar(browser: Browser, tab: Tab, home: () -> Unit, tabs: () -> Unit, leave: (String) -> Unit, clear: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val close = { menu = false }
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer), Arrangement.SpaceEvenly) {
        Tool("Назад", Icons.AutoMirrored.Default.ArrowBack, tab.canGoBack) { tab.back() }
        Tool("Вперёд", Icons.AutoMirrored.Default.ArrowForward, tab.canGoForward) { tab.forward() }
        Tool("Главная", Icons.Default.GridView, tag = "browser-home", action = home)
        Tool("Вкладки", Icons.Default.Tab, tag = "browser-tabs", action = tabs)
        Box {
            Tool("Ещё", Icons.Default.MoreHoriz) { menu = true }
            DropdownMenu(menu, close) {
                if (tab.service.id != Service.web.id) {
                    Item(if (browser.library.isFavorite(tab.service)) "Убрать из избранного" else "В избранное") {
                        close()
                        browser.library.toggleFavorite(tab.service)
                    }
                }
                Item("Поделиться") {
                    close()
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tab.url)
                    context.startActivity(Intent.createChooser(send, null))
                }
                Item("Открыть в браузере") { close(); leave(tab.url) }
                Item(if (tab.isDesktop) "Версия для телефона" else "Версия для компьютера") { close(); tab.toggleDesktop() }
                Item("Закрыть вкладку") { close(); browser.close(tab) }
                Item("Выйти и очистить данные", risky = true) { close(); clear() }
            }
        }
    }
}

@Composable
private fun Tool(title: String, icon: ImageVector, enabled: Boolean = true, tag: String = "", action: () -> Unit) =
    IconButton(action, Modifier.size(52.dp).testTag(tag), enabled) {
        Icon(icon, title, tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.35f))
    }

/** Questions of the site: first to the person, then to Android, if it has not allowed this to the app yet. */
@Composable
private fun Questions(tab: Tab) {
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { given ->
        // An approximate place is enough, so one of the two location permissions will do.
        val place = given.filterKeys { it.endsWith("LOCATION") }
        tab.answer(if (place.isNotEmpty()) place.values.any { it } else given.values.all { it })
    }
    tab.question?.let { question ->
        var asking by remember(question) { mutableStateOf(false) }
        if (!asking) AlertDialog(
            onDismissRequest = { tab.answer(false) },
            title = { Text(question.title) },
            text = { Text(question.text) },
            confirmButton = {
                TextButton({
                    asking = question.permissions.isNotEmpty()
                    if (asking) permissions.launch(question.permissions.toTypedArray()) else tab.answer(true)
                }) { Text(question.yes) }
            },
            dismissButton = { TextButton({ tab.answer(false) }) { Text("Отмена") } })
    }
}

@Composable
private fun Files(tab: Tab) {
    val context = LocalContext.current
    val request = tab.files ?: return
    var photo by remember(request) { mutableStateOf<Uri?>(null) }
    val finish = { files: Array<Uri>? ->
        tab.files = null
        request.answer(files)
    }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val clip = result.data?.clipData
        finish(if (clip != null && result.resultCode == -1) Array(clip.itemCount) { clip.getItemAt(it).uri }
            else FileChooserParams.parseResult(result.resultCode, result.data))
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        finish(if (taken) photo?.let { arrayOf(it) } else null)
    }
    val shoot = {
        val folder = File(context.cacheDir, "camera").apply { mkdirs() }
        photo = FileProvider.getUriForFile(context, context.packageName + ".files", File(folder, "${System.currentTimeMillis()}.jpg"))
        runCatching { camera.launch(photo!!) }.onFailure { finish(null) }
        Unit
    }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) shoot() else finish(null) }
    LaunchedEffect(request) {
        val params = request.params
        if (params.isCaptureEnabled && params.acceptTypes.any { it.startsWith("image") }) {
            allow.launch(android.Manifest.permission.CAMERA)
        } else {
            val intent = params.createIntent().putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
            runCatching { chooser.launch(intent) }.onFailure { finish(null) }
        }
    }
}
