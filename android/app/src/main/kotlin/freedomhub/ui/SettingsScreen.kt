package freedomhub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import freedomhub.BuildConfig
import freedomhub.core.Browser
import freedomhub.core.Connection
import freedomhub.core.Route

@Composable
fun SettingsScreen(browser: Browser, connection: Connection, theme: Theme, restart: () -> Unit,
                   serverOpen: Boolean, showServer: (Boolean) -> Unit, setTheme: (Theme) -> Unit) {
    var clearing by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    if (serverOpen) return ServerScreen(connection, restart) { showServer(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 8.dp, 16.dp, 24.dp),
        Arrangement.spacedBy(8.dp)) {
        ScreenTitle("Настройки")
        Group("Вид") {
            Box {
                Value("Тема", theme.title) { choosing = true }
                DropdownMenu(choosing, { choosing = false }) {
                    Theme.entries.forEach { Item(it.title) { choosing = false; setTheme(it) } }
                }
            }
        }
        Group("Соединение", if (connection.route == Route.Direct) "Сайты открываются напрямую. Если какой-то закрыт в вашей сети, подключите свой сервер."
            else "Сайты открываются через ваш сервер.") {
            Value("Интернет", if (connection.isOnline) "Есть" else "Нет")
            Value("Мой сервер", when (connection.route) {
                Route.Direct -> "Выключен"
                Route.Blocked -> "Не настроен"
                is Route.Node -> when (connection.nodeState) {
                    Connection.NodeState.Works -> "Работает"
                    Connection.NodeState.Failed -> "Не отвечает"
                    else -> "Проверяю"
                }
            }) { showServer(true) }
        }
        Group("Приватность", if (browser.library.saveFailed) "Не удалось сохранить изменения. Проверьте, есть ли на телефоне свободное место." else null,
            LocalSigns.current.bad) {
            Fact("Пароли и переписку видят только вы и сам сайт", Icons.Default.Lock)
            Fact("У каждого сервиса отдельный вход", Icons.Default.People)
            Fact("История и файлы хранятся только на этом телефоне", Icons.Default.PhoneAndroid)
            TextButton({ clearing = true }, Modifier.padding(horizontal = 4.dp)) { Text("Очистить всё", color = MaterialTheme.colorScheme.error) }
        }
        Group(null, "Freedom Hub самостоятельное приложение. Оно не связано с Instagram, Facebook, YouTube и другими сервисами из каталога. Значки приложение берёт с самих сайтов и из App Store, они принадлежат их владельцам.") {
            Value("Версия", BuildConfig.VERSION_NAME)
        }
    }
    if (clearing) Ask("Очистить всё?", "Вы выйдете из всех сервисов, вкладки закроются, история удалится. Избранное и загрузки останутся.",
        "Очистить", { clearing = false }) { browser.clearEverything() }
}

@Composable
internal fun Group(title: String?, note: String? = null, noteColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
                  content: @Composable () -> Unit) {
    if (title != null) Text(title, Modifier.padding(start = 4.dp, top = 8.dp), fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.fillMaxWidth().card().padding(vertical = 4.dp)) { content() }
    if (note != null) Text(note, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = noteColor)
}

@Composable
internal fun Value(name: String, value: String, action: (() -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().then(if (action != null) Modifier.clickable(onClick = action) else Modifier)
        .heightIn(min = 48.dp).padding(16.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        Text(value, color = if (action != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }

@Composable
private fun Fact(text: String, icon: ImageVector) =
    Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, color = MaterialTheme.colorScheme.onSurface)
    }

@Composable
internal fun Choice(text: String, on: Boolean, change: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(16.dp, 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        Switch(on, null)
    }

@Composable
internal fun Field(name: String, value: String, tag: String, type: KeyboardType = KeyboardType.Uri,
                  look: VisualTransformation = VisualTransformation.None, change: (String) -> Unit) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth().padding(12.dp, 4.dp).testTag(tag), label = { Text(name) }, singleLine = true,
        visualTransformation = look, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = type))
