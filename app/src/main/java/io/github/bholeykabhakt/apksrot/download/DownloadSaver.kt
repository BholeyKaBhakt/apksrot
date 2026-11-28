package io.github.bholeykabhakt.apksrot.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where a download was saved: a content URI to share, and a path to show. */
data class SavedFile(val uri: Uri, val location: String)

/**
 * Copies a fetched file somewhere the user can reach it: a folder they picked, or
 * `Download/ApkSrot` by default. A file of the same name saved there earlier is replaced.
 */
class DownloadSaver(private val context: Context) {

    suspend fun save(file: File, folder: Uri?): SavedFile = withContext(Dispatchers.IO) {
        if (folder != null) saveToTree(file, folder) else saveToDownloads(file)
    }

    private fun saveToDownloads(file: File): SavedFile {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        // Only rows this app created can be deleted, so another app's file of the same name stays.
        runCatching {
            resolver.delete(
                collection,
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                arrayOf(file.name, DEFAULT_RELATIVE_PATH),
            )
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType(file))
            put(MediaStore.MediaColumns.RELATIVE_PATH, DEFAULT_RELATIVE_PATH)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("Can't create ${file.name} in Downloads")
        try {
            resolver.openOutputStream(uri)?.use { output -> file.inputStream().use { it.copyTo(output) } }
                ?: throw IOException("Can't write ${file.name}")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (exception: Exception) {
            resolver.delete(uri, null, null)
            throw exception
        }
        return SavedFile(uri, DEFAULT_RELATIVE_PATH + file.name)
    }

    private fun saveToTree(file: File, folder: Uri): SavedFile {
        val tree = DocumentFile.fromTreeUri(context, folder)
            ?.takeIf { it.canWrite() } ?: throw IOException("The download folder can't be written to")
        tree.findFile(file.name)?.delete()
        val target = tree.createFile(mimeType(file), file.name) ?: throw IOException("Can't create ${file.name}")
        try {
            context.contentResolver.openOutputStream(target.uri)?.use { output ->
                file.inputStream().use { it.copyTo(output) }
            } ?: throw IOException("Can't write ${file.name}")
        } catch (exception: Exception) {
            target.delete()
            throw exception
        }
        return SavedFile(target.uri, "${tree.name ?: folder.lastPathSegment.orEmpty()}/${target.name ?: file.name}")
    }

    companion object {
        val DEFAULT_RELATIVE_PATH = "${Environment.DIRECTORY_DOWNLOADS}/ApkSrot/"

        // A generic type for .apks keeps providers from appending an extension of their own.
        fun mimeType(file: File) =
            if (file.extension == "apk") "application/vnd.android.package-archive" else "application/octet-stream"
    }
}
