package ir.voxly.app.models

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Downloaded models in [dir]. A file under its final name is always complete and verified. */
class ModelStore(private val dir: File) {

    fun file(asset: Asset) = File(dir, asset.localName)

    fun isInstalled(model: Model) = assets(model).all { file(it).exists() }

    /** Downloads whatever [model] still needs, resuming partial files. Cancellable. */
    suspend fun download(model: Model, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val missing = assets(model).filterNot { file(it).exists() }
        val total = missing.sumOf { it.size }.coerceAtLeast(1)
        var before = 0L
        for (asset in missing) {
            fetch(asset) { onProgress((before + it).toFloat() / total) }
            before += asset.size
        }
    }

    /** The shared VAD and paragraph files stay. */
    fun delete(model: Model) {
        file(model.asset).delete()
        File(dir, model.asset.name + ".part").delete()
    }

    private fun assets(model: Model) = listOf(Catalog.vad, Catalog.paragraphs, model.asset)

    private suspend fun fetch(asset: Asset, onBytes: (Long) -> Unit) {
        val part = File(dir, asset.name + ".part")
        if (part.length() > asset.size) part.delete()
        if (part.length() < asset.size) receive(asset, part, onBytes)
        if (part.length() != asset.size) throw IOException("download incomplete") // kept for resume
        if (sha256(part) != asset.sha256) {
            part.delete()
            throw IOException("checksum mismatch")
        }
        val unpacked = File(dir, asset.localName + ".tmp")
        GZIPInputStream(part.inputStream()).use { input -> unpacked.outputStream().use { input.copyTo(it) } }
        if (!unpacked.renameTo(file(asset))) throw IOException("cannot save model")
        part.delete()
    }

    private suspend fun receive(asset: Asset, part: File, onBytes: (Long) -> Unit) {
        val connection = URL(asset.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            val from = part.length()
            if (from > 0) connection.setRequestProperty("Range", "bytes=$from-")
            val resumed = when (val status = connection.responseCode) {
                HttpURLConnection.HTTP_PARTIAL -> true
                HttpURLConnection.HTTP_OK -> false
                else -> throw IOException("server answered $status")
            }
            var done = if (resumed) from else 0L
            connection.inputStream.use { input ->
                FileOutputStream(part, resumed).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        onBytes(done)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
