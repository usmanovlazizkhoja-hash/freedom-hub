package freedomhub.ui

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import freedomhub.core.Profiles
import freedomhub.core.Service

/** Keeps the progress of the game apart from all the sites. The address belongs to nobody. */
private val place = Service.web.copy(id = "enot", storeID = "5E0B7A54-3D0F-4C7B-9B6E-0D1C2A9F8E35", url = "https://enot.freedomhub.invalid/")

@Composable
fun GameCard(play: () -> Unit) = Row(
    Modifier.fillMaxWidth().card().clickable(onClick = play).testTag("open-game").padding(14.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.5.dp)).background(Color(0xFFE8663C)).clearAndSetSemantics {}, Alignment.Center) {
        Text("🦝", fontSize = 28.sp)
    }
    Column(Modifier.weight(1f)) {
        Text("Енот и сто миллиардов", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface)
        Text("Наша игра. Работает без интернета", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Our own game, a page inside the app (see game/pack.py). Its web view cannot use the network at all. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GameScreen(close: () -> Unit) {
    val context = LocalContext.current
    val page = remember {
        WebView(context).apply {
            Profiles.attach(this, place)
            settings.blockNetworkLoads = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            // Without these the page takes its own height for the height of the screen.
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            loadDataWithBaseURL(place.url, context.assets.open("enot.html").reader().use { it.readText() }, "text/html", "utf-8", null)
        }
    }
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
            Text("Енот и сто миллиардов", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            TextButton(leave, Modifier.testTag("close-game")) { Text("Закрыть") }
        }
        AndroidView({ page }, Modifier.weight(1f).fillMaxWidth())
    }
}
