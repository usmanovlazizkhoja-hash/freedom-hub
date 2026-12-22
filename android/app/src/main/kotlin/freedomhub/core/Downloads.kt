package freedomhub.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.Executors

class DownloadItem internal constructor(name: String) {
    enum class State { Running, Done, Failed, Cancelled }

    val id: String = UUID.randomUUID().toString()
    var name by mutableStateOf(name)
        internal set
    var file by mutableStateOf<File?>(null)
        internal set
    /** Negative while the size is not known. */
    var fraction by mutableFloatStateOf(-1f)
        internal set
    var state by mutableStateOf(State.Running)
        internal set

    @Volatile internal var socket: Closeable? = null
    @Volatile internal var stopped = false
}

/** Saves files to the app's own folder, one subfolder for each download. Used from the main thread. */
class Downloads(private val context: Context, route: Route, private val folder: File = File(context.filesDir, "Downloads")) {
    private val http = Http(route)
    private val workers = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())
    private val list = mutableStateListOf<DownloadItem>()
    val items: List<DownloadItem> get() = list

    init {
        list += folder.listFiles().orEmpty().sortedByDescending { it.lastModified() }.mapNotNull { place ->
            // The app was closed in the middle of this one.
            if (File(place, UNFINISHED).exists()) {
                place.deleteRecursively()
                return@mapNotNull null
            }
            val file = place.listFiles()?.firstOrNull() ?: return@mapNotNull null
            DownloadItem(file.name).apply {
                this.file = file
                fraction = 1f
                state = DownloadItem.State.Done
            }
        }
    }

    /** [headers] gives the sign-in of the site that the file comes from, for each address on the way to it. */
    fun start(url: String, headers: (String) -> Map<String, String>) {
        val item = add()
        workers.execute {
            work(item) {
                http.get(url, { item.socket = it; if (item.stopped) it.close() }, headers).use { answer ->
                    if (answer.code != 200) throw IOException("answer ${answer.code}")
                    val name = fileName(answer.header("Content-Disposition"), answer.url, answer.header("Content-Type"))
                    save(item, name, answer.body, answer.length)
                }
            }
        }
    }

    /** A file that the page made by itself. */
    fun start(bytes: ByteArray, name: String?, type: String?) {
        val item = add()
        workers.execute {
            work(item) { save(item, name?.let(::safeName) ?: fileName(null, "", type), bytes.inputStream(), bytes.size.toLong()) }
        }
    }

    fun startData(url: String) {
        val head = url.substringBefore(',').removePrefix("data:")
        val body = url.substringAfter(',', "")
        val bytes = runCatching {
            if (head.endsWith(";base64")) Base64.decode(Uri.decode(body), Base64.DEFAULT) else Uri.decode(body).toByteArray()
        }.getOrDefault(ByteArray(0))
        start(bytes, null, head.substringBefore(';'))
    }

    private fun add() = DownloadItem("Файл").also { list.add(0, it) }

    private fun work(item: DownloadItem, action: () -> File) {
        val result = runCatching(action)
        main.post {
            if (item.state != DownloadItem.State.Running) {
                own(item).deleteRecursively()
            } else {
                result.onSuccess {
                    item.file = it
                    item.fraction = 1f
                    item.state = DownloadItem.State.Done
                }.onFailure {
                    own(item).deleteRecursively()
                    item.state = DownloadItem.State.Failed
                }
            }
            item.socket = null
        }
    }

    private fun save(item: DownloadItem, name: String, body: InputStream, length: Long): File {
        main.post { item.name = name }
        // A file stays in this folder until it is complete.
        val place = File(own(item), UNFINISHED)
        if (!place.mkdirs()) throw IOException("no folder")
        val part = File(place, name)
        FileOutputStream(part).use { output ->
            val buffer = ByteArray(1 shl 16)
            var saved = 0L
            var shown = 0L
            while (true) {
                if (item.stopped) throw IOException("stopped")
                val count = body.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
                saved += count
                if (length > 0 && saved - shown > length / 100) {
                    shown = saved
                    main.post { item.fraction = saved.toFloat() / length }
                }
            }
            output.fd.sync()
        }
        val file = File(own(item), name)
        if (!part.renameTo(file) || !place.delete()) throw IOException("cannot finish")
        return file
    }

    fun cancel(item: DownloadItem) {
        if (item.state != DownloadItem.State.Running) return
        item.state = DownloadItem.State.Cancelled
        item.stopped = true
        val socket = item.socket
        workers.execute { runCatching { socket?.close() } }
    }

    fun remove(item: DownloadItem) {
        cancel(item)
        item.file?.parentFile?.deleteRecursively()
        list.remove(item)
    }

    private fun own(item: DownloadItem) = File(folder, item.id)

    /** An address that another app may open once. */
    fun share(item: DownloadItem): Uri? =
        item.file?.let { FileProvider.getUriForFile(context, context.packageName + ".files", it) }

    fun type(item: DownloadItem): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(item.name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    /** Puts a copy into the phone's common Downloads folder. */
    fun copyToPhone(item: DownloadItem, done: (Boolean) -> Unit) {
        val file = item.file ?: return done(false)
        val type = type(item)
        workers.execute {
            val resolver = context.contentResolver
            val place = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            var target: Uri? = null
            val copied = runCatching {
                target = resolver.insert(place, ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                    put(MediaStore.Downloads.MIME_TYPE, type)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                })
                resolver.openOutputStream(target!!)!!.use { output -> file.inputStream().use { it.copyTo(output) } }
                resolver.update(target, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            }.isSuccess
            if (!copied) runCatching { target?.let { resolver.delete(it, null, null) } }
            main.post { done(copied) }
        }
    }

    companion object {
        private const val UNFINISHED = ".unfinished"

        /** A site must not be able to choose a folder or a hidden name. */
        fun safeName(suggested: String): String {
            val cleaned = suggested.map { if (it in "/\\:*?\"<>|" || it.isISOControl()) '_' else it }.joinToString("")
                .trim { it == '.' || it.isWhitespace() }
            if (cleaned.isEmpty()) return "Файл"
            if (cleaned.length <= 80) return cleaned
            val end = cleaned.substringAfterLast('.', "")
            return cleaned.take(70) + if (end.isEmpty() || end.length > 9) "" else ".$end"
        }

        fun fileName(disposition: String?, url: String, type: String?): String {
            val header = disposition.orEmpty()
            val wide = Regex("""filename\*\s*=\s*([\w-]+)'[^']*'([^;]+)""", RegexOption.IGNORE_CASE).find(header)
                ?.let { runCatching { URLDecoder.decode(it.groupValues[2].trim('"', ' ').replace("+", "%2B"), it.groupValues[1]) }.getOrNull() }
            val plain = Regex("""filename\s*=\s*(?:"((?:\\.|[^"\\])*)"|([^;]+))""", RegexOption.IGNORE_CASE).find(header)
                // Android reads headers byte by byte, but most sites write names in UTF-8.
                ?.let { String((it.groupValues[1].ifEmpty { it.groupValues[2] }).trim().toByteArray(Charsets.ISO_8859_1)) }
            val last = url.substringAfter("://", "").substringBefore('?').substringBefore('#')
                .takeIf { '/' in it }?.substringAfterLast('/')
                ?.let { runCatching { URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }.getOrNull() }
            val name = safeName(wide ?: plain ?: last.orEmpty())
            if ('.' in name) return name
            val end = type?.substringBefore(';')?.trim()?.lowercase()?.let { extension(it) }
            return if (end == null) name else "$name.$end"
        }

        private fun extension(type: String): String? =
            runCatching { MimeTypeMap.getSingleton().getExtensionFromMimeType(type) }.getOrNull()
    }
}
