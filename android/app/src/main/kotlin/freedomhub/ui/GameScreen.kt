package freedomhub.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.AssetManager
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import freedomhub.core.Profiles
import freedomhub.core.Service
import java.io.ByteArrayInputStream

/**
 * Our own games, pages inside the app (see game/pack.py and game/folder.py). [id] is the name of the page file, or of
 * the folder in games/ when the game consists of many files ([isFolder]).
 */
enum class Game(val id: String, val title: String, val summary: String, val sign: String, val color: Color, storeID: String,
                val isFolder: Boolean = false) {
    Chay("chay", "Чайхана в Ташкенте", "Готовьте плов и встречайте гостей", "🍲", Color(0xFFC5283A),
        "2D94F7A1-0C5E-4B38-A6D2-71E8B3C94F06", true),
    Karavan("karavan", "Карточный поход", "Проведите караван по Шёлковому пути", "🐪", Color(0xFFD9962F),
        "84B1E6C3-5F2A-4D97-9E0B-C6A3D7285E1F", true),
    Silk("silk", "Шёлковая фабрика", "Постройте фабрику шёлка", "🧵", Color(0xFF178A96),
        "F06A3B9D-7E14-4C82-B5D9-1A8E4F72C063", true),
    Babushka("babushka", "Бабушка переезжает", "Донесите диван с бабушкой", "🛋️", Color(0xFFE8437F),
        "6C27D8E5-B39F-4A10-8D46-E5F1709B2AC4", true),
    Enot("enot", "Енот и сто миллиардов", "Разбивайте копилки", "🦝", Color(0xFFE8663C),
        "5E0B7A54-3D0F-4C7B-9B6E-0D1C2A9F8E35"),
    Cover("cover", "Под прикрытием", "Прячьтесь в толпе", "🐧", Color(0xFF2F7F9E),
        "A3C5D1F2-6B84-4E0A-8F37-52C9E07B14D6"),
    Normal("normal", "The New Normal", "Введите моду на смешную походку", "🕺", Color(0xFF7A55C7),
        "C8E21B7D-94A3-4D56-B1F0-3E6A7D2C5B49");

    /** Keeps the progress of the game apart from all the sites. The address belongs to nobody. */
    private val place = Service.web.copy(id = id, storeID = storeID, url = "https://$id.freedomhub.invalid/")

    /** The web view of a game cannot use the network at all. */
    @SuppressLint("SetJavaScriptEnabled")
    fun page(context: Context) = WebView(context).apply {
        Profiles.attach(this, place)
        settings.blockNetworkLoads = true
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        // Without these the page takes its own height for the height of the screen.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        if (isFolder) {
            settings.mediaPlaybackRequiresUserGesture = false
            settings.textZoom = 100
            webViewClient = GameFiles(context.assets, place.url)
            loadUrl(place.url)
        } else loadDataWithBaseURL(place.url, context.assets.open("${place.id}.html").reader().use { it.readText() }, "text/html", "utf-8", null)
    }
}

/** Gives a game its own files from games/ and nothing else. The saved game belongs to [origin]: do not change it. */
private class GameFiles(private val assets: AssetManager, private val origin: String) : WebViewClient() {
    private val types = mapOf("html" to "text/html", "js" to "text/javascript", "css" to "text/css",
        "webp" to "image/webp", "woff2" to "font/woff2")

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
        val path = request.url.path.orEmpty().trimStart('/').ifEmpty { "index.html" }
        val type = types[path.substringAfterLast('.')]
        val file = if (type == null || ".." in path || !request.url.toString().startsWith(origin)) null
            else runCatching { assets.open(request.url.host!!.substringBefore('.') + "/" + path) }.getOrNull()
        return if (file != null) WebResourceResponse(type, if (type!!.startsWith("text/")) "utf-8" else null, file)
            else WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
}

/** What we have made ourselves stands apart from other people's sites. */
@Composable
fun Studio(play: (Game) -> Unit) = Column(
    Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(22.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF6D28D9), Color(0xFF1D4ED8)))).padding(16.dp),
    Arrangement.spacedBy(14.dp),
) {
    Column {
        Text("Freedom Studio", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold, color = Color.White)
        Text("Наши игры. Работают без интернета", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
    }
    BoxWithConstraints {
        val columns = (maxWidth / 98.dp).toInt().coerceIn(3, Game.entries.size)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Game.entries.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { GameCard(it, Modifier.weight(1f)) { play(it) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun GameCard(game: Game, modifier: Modifier, play: () -> Unit) = Column(
    modifier.clip(RoundedCornerShape(18.dp)).clickable(onClickLabel = game.summary, onClick = play).testTag("open-" + game.id).padding(4.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
) {
    Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(game.color)
        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(18.dp)).clearAndSetSemantics {}, Alignment.Center) {
        Text(game.sign, fontSize = 34.sp)
    }
    Text(game.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Color.White,
        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

private const val SAVE = "typeof save == 'function' && save(); true"

@Composable
fun GameScreen(game: Game, close: () -> Unit) {
    val context = LocalContext.current
    val page = remember { game.page(context) }
    val leave = { page.evaluateJavascript(SAVE) { close() } }
    val life = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(page) {
        val watcher = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) page.evaluateJavascript(SAVE) { page.onPause() }
            if (event == Lifecycle.Event.ON_RESUME) page.onResume()
        }
        life.addObserver(watcher)
        onDispose {
            life.removeObserver(watcher)
            (page.parent as? ViewGroup)?.removeView(page)
            page.destroy()
        }
    }
    // A game may first close what is open inside it.
    BackHandler { page.evaluateJavascript("(window.goBack || window.appBack || (() => false))()") { if (it != "true") leave() } }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable(false) {}.systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 16.dp, end = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(game.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            TextButton(leave, Modifier.testTag("close-game")) { Text("Закрыть") }
        }
        AndroidView({ page }, Modifier.weight(1f).fillMaxWidth())
    }
}
