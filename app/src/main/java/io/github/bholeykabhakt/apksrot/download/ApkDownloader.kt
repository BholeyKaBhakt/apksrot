package io.github.bholeykabhakt.apksrot.download

import com.aurora.gplayapi.model.AppFile
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Bytes fetched so far out of everything a download needs. */
data class DownloadProgress(val downloadedBytes: Long, val totalBytes: Long) {
    val fraction: Float
        get() = if (totalBytes <= 0) 0f else (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
}

/** Raised when a file still doesn't match the hash Play announced after every retry. */
class HashMismatchException(fileName: String) : IOException("Hash mismatch for $fileName")

/**
 * Fetches the APK files Play resolved, checking each against the hash Play sent with it.
 *
 * A file already on disk with the right hash is kept, so a retried download only fetches what
 * is missing. Each file gets [attempts] tries before the download fails.
 */
class ApkDownloader(
    private val httpClient: OkHttpClient,
    private val attempts: Int = 3,
) {
    suspend fun download(
        files: List<AppFile>,
        directory: File,
        onProgress: (DownloadProgress) -> Unit = {},
    ): List<File> = withContext(Dispatchers.IO) {
        directory.mkdirs()
        val total = files.sumOf { it.size }
        var finished = 0L
        files.map { file ->
            val target = File(directory, file.name)
            if (!target.matches(file)) {
                fetchWithRetries(file, target) { bytes -> onProgress(DownloadProgress(finished + bytes, total)) }
            }
            finished += target.length()
            onProgress(DownloadProgress(finished, total))
            target
        }
    }

    private suspend fun fetchWithRetries(file: AppFile, target: File, onBytes: (Long) -> Unit) {
        var lastError: IOException? = null
        repeat(attempts) {
            try {
                fetch(file, target, onBytes)
                if (target.matches(file)) return
                lastError = HashMismatchException(file.name)
            } catch (exception: IOException) {
                lastError = exception
            }
            target.delete()
        }
        throw lastError ?: IOException("Download of ${file.name} failed")
    }

    private suspend fun fetch(file: AppFile, target: File, onBytes: (Long) -> Unit) {
        val context = kotlin.coroutines.coroutineContext
        val call = httpClient.newCall(Request.Builder().url(file.url).build())
        call.execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${file.name}")
            val body = response.body
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var written = 0L
                    var lastReport = 0L
                    while (true) {
                        context.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (written - lastReport >= REPORT_EVERY_BYTES) {
                            lastReport = written
                            onBytes(written)
                        }
                    }
                    onBytes(written)
                }
            }
        }
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
        const val REPORT_EVERY_BYTES = 256 * 1024L
    }
}

/** Whether this file exists and has the hash Play announced for [file] (SHA-256, else SHA-1). */
internal fun File.matches(file: AppFile): Boolean {
    if (!isFile) return false
    val (algorithm, expected) = when {
        file.sha256.isNotBlank() -> "SHA-256" to file.sha256
        file.sha1.isNotBlank() -> "SHA-1" to file.sha1
        else -> return file.size <= 0 || length() == file.size
    }
    return digest(algorithm).equals(expected, ignoreCase = true)
}

internal fun File.digest(algorithm: String): String {
    val digest = MessageDigest.getInstance(algorithm)
    inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
