package io.github.bholeykabhakt.apksrot.data

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "settings")

/** User settings, kept in a DataStore. */
class Settings(private val context: Context) {
    private val store get() = context.settingsStore

    /** The folder downloads are saved to, or null for `Download/ApkSrot`. */
    val downloadFolder: Flow<Uri?> = store.data.map { prefs -> prefs[DOWNLOAD_FOLDER]?.toUri() }

    suspend fun downloadFolder(): Uri? = downloadFolder.first()

    suspend fun setDownloadFolder(uri: Uri?) {
        store.edit { prefs -> if (uri == null) prefs.remove(DOWNLOAD_FOLDER) else prefs[DOWNLOAD_FOLDER] = uri.toString() }
    }

    private companion object {
        val DOWNLOAD_FOLDER = stringPreferencesKey("download_folder")
    }
}
