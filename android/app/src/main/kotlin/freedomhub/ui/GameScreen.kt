package freedomhub.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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

/** Our own games, pages inside the app (see game/pack.py). [id] is the name of the page file. */
enum class Game(val id: String, val title: String, val summary: String, val sign: String, val color: Color, storeID: String) {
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
        loadDataWithBaseURL(place.url, context.assets.open("${place.id}.html").reader().use { it.readText() }, "text/html", "utf-8", null)
    }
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
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Game.entries.forEach { GameCard(it, Modifier.weight(1f)) { play(it) } }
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

@Composable
fun GameScreen(game: Game, close: () -> Unit) {
    val context = LocalContext.current
    val page = remember { game.page(context) }
    val leave = { page.evaluateJavascript("save(); true") { close() } }
    val life = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(page) {
        val watcher = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) page.evaluateJavascript("save()") { page.onPause() }
            if (event == Lifecycle.Event.ON_RESUME) page.onResume()
        }
        life.addObserver(watcher)
        onDispose {
            life.removeObserver(watcher)
            (page.parent as? ViewGroup)?.removeView(page)
            page.destroy()
        }
    }
    BackHandler(onBack = leave)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable(false) {}.systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 16.dp, end = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(game.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            TextButton(leave, Modifier.testTag("close-game")) { Text("Закрыть") }
        }
        AndroidView({ page }, Modifier.weight(1f).fillMaxWidth())
    }
}
