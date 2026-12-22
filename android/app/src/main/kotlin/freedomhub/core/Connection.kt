package freedomhub.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.io.IOException
import kotlin.concurrent.thread

/** Shows internet and node separately and holds the node settings. */
class Connection(context: Context) {
    enum class Answer { Connected, Silent, NotSaved }
    enum class NodeState { Unknown, Checking, Works, Failed }

    private val preferences = context.getSharedPreferences("node", Context.MODE_PRIVATE)
    private val keys = KeyBox(preferences)
    private val main = Handler(Looper.getMainLooper())

    var enabled by mutableStateOf(preferences.getBoolean("enabled", false))
        private set
    var address by mutableStateOf(NodeAddress(
        preferences.getString("host", "").orEmpty(), preferences.getInt("port", 8443),
        preferences.getString("user", "").orEmpty(), preferences.getBoolean("encrypted", true)))
        private set
    var key by mutableStateOf(keys.read())
        private set

    /** The route in use since the app started. */
    val route: Route = Route.resolve(enabled, address, key)
    var isOnline by mutableStateOf(true)
        private set
    var nodeState by mutableStateOf(NodeState.Unknown)
        private set

    /** A server from a link or a pasted code. Nothing changes until the person agrees. */
    var offered by mutableStateOf<ServerCode?>(null)

    val needsRestart: Boolean get() = Route.resolve(enabled, address, key) != route

    init {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        isOnline = manager.activeNetwork != null
        manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { isOnline = true }
            override fun onLost(network: Network) { isOnline = false }
        }, main)
    }

    fun save(enabled: Boolean, address: NodeAddress, key: String): Boolean {
        if (!keys.write(key)) return false
        preferences.edit(commit = true) {
            putBoolean("enabled", enabled)
            putString("host", address.host)
            putInt("port", address.port)
            putString("user", address.user)
            putBoolean("encrypted", address.encrypted)
        }
        this.enabled = enabled
        this.address = address
        this.key = key
        return true
    }

    /** Switches the server on, but only one that answers: otherwise every site would stop opening. */
    fun connect(code: ServerCode, done: (Answer) -> Unit) {
        thread {
            val works = reaches(Route.Node(code.address, code.key))
            main.post {
                done(if (!works) Answer.Silent else if (save(true, code.address, code.key)) Answer.Connected else Answer.NotSaved)
            }
        }
    }

    fun check() {
        if (route !is Route.Node || nodeState == NodeState.Checking) return
        nodeState = NodeState.Checking
        thread {
            val works = reaches(route)
            main.post { nodeState = if (works) NodeState.Works else NodeState.Failed }
        }
    }

    companion object {
        /** Opens Google's small empty test page through a route. */
        fun reaches(route: Route, url: String = "https://www.gstatic.com/generate_204"): Boolean = try {
            Http(route).get(url).use { it.code in 200..299 }
        } catch (_: IOException) {
            false
        }
    }
}
