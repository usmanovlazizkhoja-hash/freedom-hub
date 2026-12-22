package freedomhub.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import freedomhub.BuildConfig
import freedomhub.core.Browser
import freedomhub.core.Connection
import freedomhub.core.NodeAddress
import freedomhub.core.Route

@Composable
fun SettingsScreen(browser: Browser, connection: Connection, theme: Theme, restart: () -> Unit, setTheme: (Theme) -> Unit) {
    var node by rememberSaveable { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    if (node) return NodeScreen(connection, restart) { node = false }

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
        Group("Соединение", "Сейчас узел нужен только для испытаний. Без него сайты открываются напрямую, как в обычном браузере.") {
            Value("Интернет", if (connection.isOnline) "Есть" else "Нет")
            Value("Сетевой узел", when (connection.route) {
                Route.Direct -> "Выключен"
                Route.Blocked -> "Не настроен"
                is Route.Node -> when (connection.nodeState) {
                    Connection.NodeState.Works -> "Работает"
                    Connection.NodeState.Failed -> "Не отвечает"
                    else -> "Проверяю"
                }
            }) { node = true }
        }
        Group("Приватность", if (browser.library.saveFailed) "Не удалось сохранить изменения. Проверьте, есть ли на телефоне свободное место." else null,
            LocalSigns.current.bad) {
            Fact("Пароли и переписку видят только вы и сам сайт", Icons.Default.Lock)
            Fact("У каждого сервиса отдельный вход", Icons.Default.People)
            Fact("История и файлы хранятся только на этом телефоне", Icons.Default.PhoneAndroid)
            TextButton({ clearing = true }, Modifier.padding(horizontal = 4.dp)) { Text("Очистить всё", color = MaterialTheme.colorScheme.error) }
        }
        Group(null, "Freedom Hub самостоятельное приложение. Оно не связано с Instagram, Facebook, YouTube и другими сервисами из каталога. Значки приложение берёт с самих сайтов, они принадлежат их владельцам.") {
            Value("Версия", BuildConfig.VERSION_NAME)
        }
    }
    if (clearing) Ask("Очистить всё?", "Вы выйдете из всех сервисов, вкладки закроются, история удалится. Избранное и загрузки останутся.",
        "Очистить", { clearing = false }) { browser.clearEverything() }
}

@Composable
private fun NodeScreen(connection: Connection, restart: () -> Unit, back: () -> Unit) {
    BackHandler(onBack = back)
    var enabled by rememberSaveable { mutableStateOf(connection.enabled) }
    var host by rememberSaveable { mutableStateOf(connection.address.host) }
    var port by rememberSaveable { mutableStateOf(connection.address.port.toString()) }
    var user by rememberSaveable { mutableStateOf(connection.address.user) }
    var encrypted by rememberSaveable { mutableStateOf(connection.address.encrypted) }
    // Not "saveable": the key must not get into the state that Android writes to the disk.
    var key by remember { mutableStateOf(connection.key) }
    var failed by remember { mutableStateOf(false) }
    val filled = NodeAddress(host.trim(), port.toIntOrNull() ?: 0, user.trim(), encrypted)

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp, 8.dp, 16.dp, 24.dp),
        Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.AutoMirrored.Default.ArrowBack, "Назад", tint = MaterialTheme.colorScheme.onSurface) }
            ScreenTitle("Сетевой узел")
        }
        Group(null, "Если узел не отвечает, сайты не откроются. Приложение не перейдёт на прямое соединение само. " +
            "Видеозвонки на сайтах с узлом не работают: они раскрыли бы ваш настоящий адрес.") {
            Choice("Открывать сайты через узел", enabled) { enabled = it }
        }
        Group("Данные узла") {
            Field("Адрес", host, "node-host") { host = it }
            Field("Порт", port, "node-port", KeyboardType.Number) { port = it }
            Field("Имя", user, "node-user") { user = it }
            Field("Ключ", key, "node-key", KeyboardType.Password, PasswordVisualTransformation()) { key = it }
            Choice("Шифровать связь с узлом", encrypted) { encrypted = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button({ failed = !connection.save(enabled, filled, key.trim()) }, enabled = !enabled || (filled.isComplete && key.isNotBlank())) {
                Text("Сохранить")
            }
            if (connection.route is Route.Node) {
                TextButton(connection::check, enabled = connection.nodeState != Connection.NodeState.Checking) { Text("Проверить узел") }
            }
        }
        if (failed) Text("Телефон не дал сохранить ключ. Попробуйте ещё раз.", color = LocalSigns.current.bad)
        else if (connection.needsRestart) {
            Text("Сохранено. Изменения сработают после перезапуска Freedom Hub.", color = LocalSigns.current.caution)
            Button(restart) { Text("Перезапустить") }
        }
    }
}

@Composable
private fun Group(title: String?, note: String? = null, noteColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
                  content: @Composable () -> Unit) {
    if (title != null) Text(title, Modifier.padding(start = 4.dp, top = 8.dp), fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.fillMaxWidth().card().padding(vertical = 4.dp)) { content() }
    if (note != null) Text(note, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = noteColor)
}

@Composable
private fun Value(name: String, value: String, action: (() -> Unit)? = null) =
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
private fun Choice(text: String, on: Boolean, change: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(16.dp, 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        Switch(on, null)
    }

@Composable
private fun Field(name: String, value: String, tag: String, type: KeyboardType = KeyboardType.Uri,
                  look: VisualTransformation = VisualTransformation.None, change: (String) -> Unit) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth().padding(12.dp, 4.dp).testTag(tag), label = { Text(name) }, singleLine = true,
        visualTransformation = look, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = type))
