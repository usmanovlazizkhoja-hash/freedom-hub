package freedomhub.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import freedomhub.core.Icons
import freedomhub.core.Service

enum class Theme(val title: String) { Dark("Тёмная"), Light("Светлая"), System("Как на телефоне") }

/** Colours of the prospectus that Material has no place for. */
class Signs(val good: Color, val caution: Color, val bad: Color)

val LocalSigns = staticCompositionLocalOf { Signs(Color(0xFF22C55E), Color(0xFFF59E0B), Color(0xFFEF4444)) }

private val dark = darkColorScheme(
    primary = Color(0xFF4DA3FF), onPrimary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF24476F), onSecondaryContainer = Color(0xFFF8FAFC),
    background = Color(0xFF0F172A), onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0F172A), onSurface = Color(0xFFF8FAFC), onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF0F172A), surfaceContainerLow = Color(0xFF1E293B),
    surfaceContainer = Color(0xFF1E293B), surfaceContainerHigh = Color(0xFF1E293B), surfaceContainerHighest = Color(0xFF334155),
    outline = Color(0xFF64748B), outlineVariant = Color(0xFF334155), error = Color(0xFFF87171))

private val light = lightColorScheme(
    primary = Color(0xFF0B62C4), onPrimary = Color.White,
    secondaryContainer = Color(0xFFD5E7FB), onSecondaryContainer = Color(0xFF0F172A),
    background = Color(0xFFF1F5F9), onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF1F5F9), onSurface = Color(0xFF0F172A), onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = Color(0xFF64748B), outlineVariant = Color(0xFFCBD5E1), error = Color(0xFFB91C1C))

@Composable
fun isDark(theme: Theme): Boolean = theme == Theme.Dark || (theme == Theme.System && isSystemInDarkTheme())

@Composable
fun HubTheme(theme: Theme, content: @Composable () -> Unit) {
    val dark = isDark(theme)
    val signs = if (dark) LocalSigns.current else Signs(Color(0xFF15803D), Color(0xFFB45309), Color(0xFFB91C1C))
    CompositionLocalProvider(LocalSigns provides signs) {
        MaterialTheme(if (dark) freedomhub.ui.dark else light, content = content)
    }
}

val LocalIcons = staticCompositionLocalOf<Icons?> { null }

/** The icon that the site itself shows in browsers, or our own tile with a letter. */
@Composable
fun ServiceTile(service: Service, size: Dp = 52.dp) {
    val color = Color(0xFF000000 or (service.color.toLongOrNull(16) ?: 0x475569))
    val icon = LocalIcons.current?.get(service)
    if (icon != null) return Image(icon.asImageBitmap(), null,
        Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Color.White))
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.18f), color)))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) { Text(service.name.take(1).uppercase(), color = Color.White, fontSize = (size.value * 0.46f).sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun Modifier.card(): Modifier =
    clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)

/** A calm message in the middle of an empty screen. */
@Composable
fun Notice(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier,
           picture: (@Composable () -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        if (picture != null) picture() else Icon(icon, null, Modifier.size(52.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface)
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        actions()
    }
}

/** Asks before something that cannot be taken back. */
@Composable
fun Ask(title: String, text: String, yes: String, close: () -> Unit, action: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton({ close(); action() }) { Text(yes, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(close) { Text("Отмена") } })
}
