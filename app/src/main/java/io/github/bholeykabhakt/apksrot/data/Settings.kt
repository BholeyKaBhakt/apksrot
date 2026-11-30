package io.github.bholeykabhakt.apksrot.data

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.bholeykabhakt.apksrot.updates.UpdateChecks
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

    /** Hours between background checks for new versions; 0 when they are off. */
    val updateIntervalHours: Flow<Int> =
        store.data.map { prefs -> prefs[UPDATE_INTERVAL] ?: UpdateChecks.DEFAULT_INTERVAL_HOURS }

    suspend fun setUpdateIntervalHours(hours: Int) {
        store.edit { prefs -> prefs[UPDATE_INTERVAL] = hours }
    }

    /** Whether ApkSrot looks for new releases of itself on GitHub. */
    val selfUpdateChecks: Flow<Boolean> = store.data.map { prefs -> prefs[SELF_UPDATE_CHECKS] ?: true }

    suspend fun setSelfUpdateChecks(enabled: Boolean) {
        store.edit { prefs -> prefs[SELF_UPDATE_CHECKS] = enabled }
    }

    private companion object {
        val SELF_UPDATE_CHECKS = booleanPreferencesKey("self_update_checks")
        val DOWNLOAD_FOLDER = stringPreferencesKey("download_folder")
        val UPDATE_INTERVAL = intPreferencesKey("update_interval_hours")
    }
}
