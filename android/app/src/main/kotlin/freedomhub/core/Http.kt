package freedomhub.core

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.zip.GZIPInputStream
import java.util.Base64
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * A small https client for downloads and for the check of the node. The system one cannot use a node that
 * speaks only over TLS, and must never be allowed to fall back to a direct connection.
 */
class Http(private val route: Route, private val silence: Int = 60_000, private val sockets: () -> SSLSocketFactory = { SSLSocketFactory.getDefault() as SSLSocketFactory }) {

    class Answer(val url: String, val code: Int, private val headers: List<Pair<String, String>>, val body: InputStream,
                 val length: Long, private val socket: Socket) : Closeable {
        fun header(name: String): String? = headers.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
        override fun close() = socket.close()
    }

    /** Opens a page and follows redirects, only over https. [headers] is asked anew for each address. */
    fun get(url: String, onSocket: (Closeable) -> Unit = {}, headers: (String) -> Map<String, String> = { emptyMap() }): Answer {
        var next = url
        repeat(10) {
            if (!next.startsWith("https://", ignoreCase = true)) throw IOException("not https")
            val answer = ask(next, onSocket, headers(next))
            val place = answer.header("Location")
            if (answer.code !in setOf(301, 302, 303, 307, 308) || place == null) return answer
            answer.close()
            next = try {
                URI(next).resolve(place).toString()
            } catch (e: IllegalArgumentException) {
                throw IOException("bad redirect", e)
            }
        }
        throw IOException("too many redirects")
    }

    private fun ask(url: String, onSocket: (Closeable) -> Unit, headers: Map<String, String>): Answer {
        val host = Address.host(url) ?: throw IOException("bad address")
        val port = Address.port(url)
        val raw = connect(host.trim('[', ']'), port, onSocket)
        try {
            val socket = secure(raw, host.trim('[', ']'), port)
            val rest = url.substringAfter("://").let { it.substring(it.indexOfAny(charArrayOf('/', '?', '#')).let { at -> if (at < 0) it.length else at }) }
            val path = rest.substringBefore('#').let { if (it.startsWith("/")) it else "/$it" }
            val request = buildString {
                append("GET $path HTTP/1.1\r\nHost: $host${if (port == 443) "" else ":$port"}\r\n")
                append("Accept: */*\r\nAccept-Encoding: identity\r\nConnection: close\r\n")
                for ((name, value) in headers) append("$name: ${value.filter { it >= ' ' }}\r\n")
                append("\r\n")
            }
            socket.outputStream.run { write(request.toByteArray()); flush() }
            val input = BufferedInputStream(socket.inputStream, 1 shl 16)
            val head = readHead(input)
            val code = head.first().split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("not a web answer")
            val fields = head.drop(1).map { it.substringBefore(':').trim() to it.substringAfter(':').trim() }
            fun field(name: String) = fields.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
            val chunked = field("Transfer-Encoding")?.contains("chunked", ignoreCase = true) == true
            val length = if (chunked) -1 else field("Content-Length")?.toLongOrNull() ?: -1
            var body: InputStream = if (chunked) ChunkedStream(input) else if (length >= 0) ExactStream(input, length) else input
            val packed = field("Content-Encoding")?.contains("gzip", ignoreCase = true) == true
            if (packed && code == 200) body = GZIPInputStream(body)
            return Answer(url, code, fields, body, if (packed) -1 else length, socket)
        } catch (e: Exception) {
            raw.close()
            throw e
        }
    }

    /** A plain connection to the site: straight or through the node, never one instead of the other. */
    private fun connect(host: String, port: Int, onSocket: (Closeable) -> Unit): Socket = when (route) {
        Route.Blocked -> throw IOException("no route")
        Route.Direct -> dial(host, port, onSocket)
        is Route.Node -> {
            val node = route.address
            val raw = dial(node.host, node.port, onSocket)
            try {
                val socket = if (node.encrypted) secure(raw, node.host, node.port) else raw
                val target = (if (host.contains(':')) "[$host]" else host) + ":$port"
                val login = Base64.getEncoder().encodeToString("${node.user}:${route.key}".toByteArray())
                socket.outputStream.run {
                    write("CONNECT $target HTTP/1.1\r\nHost: $target\r\nProxy-Authorization: Basic $login\r\n\r\n".toByteArray())
                    flush()
                }
                // Read without a buffer: the bytes after the answer belong to the site.
                if (readHead(socket.inputStream).first().split(' ').getOrNull(1) != "200") throw IOException("the node refused")
                socket
            } catch (e: Exception) {
                raw.close()
                throw e
            }
        }
    }

    private fun dial(host: String, port: Int, onSocket: (Closeable) -> Unit): Socket {
        var problem: IOException? = null
        for (address in InetAddress.getAllByName(host)) {
            val socket = Socket()
            onSocket(socket)
            try {
                socket.connect(InetSocketAddress(address, port), 10_000)
                socket.soTimeout = silence
                return socket
            } catch (e: IOException) {
                socket.close()
                problem = e
            }
        }
        throw problem ?: IOException("no address")
    }

    private fun secure(socket: Socket, host: String, port: Int): Socket =
        (sockets().createSocket(socket, host, port, true) as SSLSocket).apply {
            sslParameters = sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
            startHandshake()
        }

    companion object {
        internal fun readHead(input: InputStream): List<String> {
            val lines = mutableListOf<String>()
            var left = 64 * 1024
            while (true) {
                val line = readLine(input, left)
                left -= line.length + 2
                if (line.isEmpty()) return lines.ifEmpty { throw IOException("empty answer") }
                lines += line
            }
        }

        internal fun readLine(input: InputStream, limit: Int): String {
            val line = StringBuilder()
            while (true) {
                when (val byte = input.read()) {
                    -1 -> throw EOFException()
                    '\n'.code -> return line.toString().removeSuffix("\r")
                    else -> line.append(byte.toChar())
                }
                if (line.length > limit) throw IOException("answer is too long")
            }
        }
    }
}

/** Ends exactly after [left] bytes. A connection that breaks earlier is an error, not an end. */
internal class ExactStream(private val input: InputStream, private var left: Long) : InputStream() {
    override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xff }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (left == 0L) return -1
        val count = input.read(buffer, offset, minOf(length.toLong(), left).toInt())
        if (count < 0) throw EOFException("the file is cut")
        left -= count
        return count
    }
}

internal class ChunkedStream(private val input: InputStream) : InputStream() {
    private var left = 0L
    private var started = false
    private var ended = false

    override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xff }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (ended) return -1
        if (left == 0L) {
            if (started) Http.readLine(input, 2)
            started = true
            left = Http.readLine(input, 1024).substringBefore(';').trim().toLongOrNull(16)?.takeIf { it >= 0 }
                ?: throw IOException("bad chunk")
            if (left == 0L) {
                ended = true
                return -1
            }
        }
        val count = input.read(buffer, offset, minOf(length.toLong(), left).toInt())
        if (count < 0) throw EOFException("the file is cut")
        left -= count
        return count
    }
}
