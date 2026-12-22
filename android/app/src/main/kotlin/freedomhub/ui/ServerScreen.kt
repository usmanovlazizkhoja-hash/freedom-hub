package freedomhub.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import freedomhub.core.Connection
import freedomhub.core.NodeAddress
import freedomhub.core.Route
import freedomhub.core.ServerCode

/** Settings of the person's own server. */
@Composable
fun ServerScreen(connection: Connection, restart: () -> Unit, back: () -> Unit) {
    var byHand by rememberSaveable { mutableStateOf(false) }
    if (byHand) return ServerDetails(connection, restart) { byHand = false }
    BackHandler(onBack = back)
    val context = LocalContext.current
    var pasteFailed by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    val isSet = connection.address.isComplete && connection.key.isNotEmpty()

    Page("Мой сервер", back) {
        Group(null, if (isSet) "Пока сервер включён, сайты открываются только через него. Если он не ответит, приложение не перейдёт на прямое соединение само. " +
            "Видеозвонки на сайтах при этом не работают: они раскрыли бы ваш настоящий адрес."
        else "Свой сервер в другой стране открывает сайты, закрытые в вашей сети. Код подключения даёт страница «Мой сервер»: скопируйте его и вставьте здесь.") {
            if (isSet) {
                Value("Адрес", connection.address.host)
                Choice("Открывать сайты через сервер", connection.enabled) {
                    saveFailed = !connection.save(it, connection.address, connection.key)
                }
            }
            Row(Modifier.padding(horizontal = 4.dp)) {
                TextButton({
                    connection.offered = clipboard(context)?.let(ServerCode::parse)
                    pasteFailed = connection.offered == null
                }) { Text(if (isSet) "Вставить другой код" else "Вставить код") }
                if (connection.route is Route.Node && !connection.needsRestart) {
                    TextButton(connection::check, enabled = connection.nodeState != Connection.NodeState.Checking) { Text("Проверить сервер") }
                }
            }
        }
        if (pasteFailed) Text("В буфере нет кода сервера. Скопируйте его целиком: он начинается с freedomhub://", color = LocalSigns.current.bad)
        if (saveFailed) SaveFailed()
        RestartNote(connection, restart)
        TextButton({ byHand = true }) { Text("Вписать вручную") }
    }
}

private fun clipboard(context: Context): String? =
    context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()

@Composable
private fun ServerDetails(connection: Connection, restart: () -> Unit, back: () -> Unit) {
    BackHandler(onBack = back)
    var host by rememberSaveable { mutableStateOf(connection.address.host) }
    var port by rememberSaveable { mutableStateOf(connection.address.port.toString()) }
    var user by rememberSaveable { mutableStateOf(connection.address.user) }
    var encrypted by rememberSaveable { mutableStateOf(connection.address.encrypted) }
    // Not "saveable": the key must not get into the state that Android writes to the disk.
    var key by remember { mutableStateOf(connection.key) }
    var failed by remember { mutableStateOf(false) }
    val filled = NodeAddress(host.trim(), port.toIntOrNull() ?: 0, user.trim(), encrypted)

    Page("Вручную", back) {
        Group(null) {
            Field("Адрес", host, "node-host") { host = it }
            Field("Порт", port, "node-port", KeyboardType.Number) { port = it }
            Field("Имя", user, "node-user") { user = it }
            Field("Ключ", key, "node-key", KeyboardType.Password, PasswordVisualTransformation()) { key = it }
            Choice("Шифровать связь с сервером", encrypted) { encrypted = it }
        }
        Button({ failed = !connection.save(true, filled, key.trim()) }, enabled = filled.isComplete && key.isNotBlank()) {
            Text("Сохранить и включить")
        }
        if (failed) SaveFailed()
        RestartNote(connection, restart)
    }
}

@Composable
private fun Page(title: String, back: () -> Unit, content: @Composable () -> Unit) =
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp, 8.dp, 16.dp, 24.dp),
        Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.AutoMirrored.Default.ArrowBack, "Назад", tint = MaterialTheme.colorScheme.onSurface) }
            ScreenTitle(title)
        }
        content()
    }

@Composable
private fun SaveFailed() = Text("Телефон не дал сохранить ключ. Попробуйте ещё раз.", color = LocalSigns.current.bad)

@Composable
private fun RestartNote(connection: Connection, restart: () -> Unit) {
    if (!connection.needsRestart) return
    Text("Сохранено. Изменения сработают после перезапуска Freedom Hub.", color = LocalSigns.current.caution)
    Button(restart) { Text("Перезапустить") }
}

/** Asks before a server from a link or a code is used: its owner sees which sites are opened. */
@Composable
fun ConnectDialog(connection: Connection, code: ServerCode, restart: () -> Unit, close: () -> Unit) {
    var step by remember(code) { mutableStateOf(Step.Asking) }
    AlertDialog(
        onDismissRequest = close,
        icon = { Icon(Icons.Default.Shield, null) },
        title = {
            Text(when (step) {
                Step.Asking, Step.Checking -> "Подключить сервер?"
                Step.Failed -> "Сервер пока не отвечает"
                Step.NotSaved -> "Не удалось сохранить ключ"
                Step.Connected -> "Сервер подключён"
            })
        },
        text = {
            Text(when (step) {
                Step.Asking, Step.Checking -> "Адрес: ${code.address.host}\n\nВсе сайты будут открываться через него. " +
                    "Подключайте только свой сервер: его владелец видит, какие сайты вы открываете."
                Step.Failed -> "Новому серверу нужно примерно 10 минут, чтобы всё установить. Проверьте интернет и попробуйте ещё раз. Пока ничего не изменилось."
                Step.NotSaved -> "Сервер отвечает, но телефон не дал сохранить ключ. Попробуйте ещё раз."
                Step.Connected -> "Осталось перезапустить Freedom Hub. После этого сайты пойдут через сервер."
            })
        },
        confirmButton = {
            if (step == Step.Connected) Button(restart) { Text("Перезапустить") }
            else Button({
                step = Step.Checking
                connection.connect(code) {
                    step = when (it) {
                        Connection.Answer.Connected -> Step.Connected
                        Connection.Answer.Silent -> Step.Failed
                        Connection.Answer.NotSaved -> Step.NotSaved
                    }
                }
            }, enabled = step != Step.Checking) {
                Text(when (step) {
                    Step.Asking -> "Подключить"
                    Step.Checking -> "Проверяю"
                    else -> "Попробовать ещё раз"
                })
            }
        },
        dismissButton = { TextButton(close) { Text(if (step == Step.Connected) "Позже" else "Отмена") } })
}

private enum class Step { Asking, Checking, Failed, NotSaved, Connected }
