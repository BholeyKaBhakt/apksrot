package io.github.bholeykabhakt.apksrot.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.bholeykabhakt.apksrot.play.PlayApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.trackedStore by preferencesDataStore(name = "tracked")

/** An app the user follows, with what Play said about it the last time it was checked. */
@Serializable
data class TrackedApp(
    val packageName: String,
    val name: String = packageName,
    val iconUrl: String = "",
    val developer: String = "",
    val playVersionName: String = "",
    val playVersionCode: Long = 0,
    /** The Play version's download size in bytes, and Play's date for it ("Nov 24, 2026"). */
    val playSize: Long = 0,
    val playUpdatedOn: String = "",
    /** When Play was last asked about this app; 0 until the first check. */
    val checkedAt: Long = 0,
    /** False once a check found the app isn't on Google Play (or not for this device). */
    val onPlay: Boolean = true,
    /** The Play version code the user was last told about, so each version is announced once. */
    val notifiedVersionCode: Long = 0,
) {
    /** Whether Play has a higher version code than [installedVersionCode]. */
    fun hasUpdate(installedVersionCode: Long?) =
        installedVersionCode != null && playVersionCode > installedVersionCode
}

/**
 * Applies a round of Play details to the tracked [apps]. An app Play didn't return is marked
 * as not on Play; one seen for the first time counts as already announced, so tracking an app
 * never reports the version it has right now as new.
 *
 * @param checked The packages that were asked about.
 */
fun mergePlayDetails(
    apps: List<TrackedApp>,
    details: List<PlayApp>,
    checked: Set<String>,
    now: Long,
): List<TrackedApp> {
    val fresh = details.associateBy { it.packageName }
    return apps.map { tracked ->
        val app = fresh[tracked.packageName]
        when {
            app != null -> tracked.copy(
                name = app.name,
                iconUrl = app.iconUrl.ifBlank { tracked.iconUrl },
                developer = app.developer.ifBlank { tracked.developer },
                playVersionName = app.versionName,
                playVersionCode = app.versionCode,
                playSize = app.size,
                playUpdatedOn = app.updatedOn,
                checkedAt = now,
                onPlay = true,
                notifiedVersionCode = tracked.notifiedVersionCode.takeIf { it > 0 } ?: app.versionCode,
            )
            tracked.packageName in checked -> tracked.copy(checkedAt = now, onPlay = false)
            else -> tracked
        }
    }
}

/** The apps the user tracks, kept as one JSON list in a DataStore. */
class TrackedApps(private val context: Context) {
    private val store get() = context.trackedStore
    private val json = Json { ignoreUnknownKeys = true }

    val apps: Flow<List<TrackedApp>> = store.data.map { prefs -> decode(prefs[APPS]) }

    suspend fun current(): List<TrackedApp> = apps.first()

    fun isTracked(packageName: String): Flow<Boolean> = apps.map { list -> list.any { it.packageName == packageName } }

    /** Tracks apps opened from Play, with their details already known. */
    suspend fun track(app: PlayApp, now: Long = System.currentTimeMillis()) = update { list ->
        if (list.any { it.packageName == app.packageName }) return@update list
        mergePlayDetails(list + TrackedApp(app.packageName), listOf(app), setOf(app.packageName), now)
    }

    /**
     * Makes the tracked set match [selection] among [candidates]: candidates in the selection are
     * tracked, those left out are dropped. Apps outside [candidates] are untouched.
     *
     * @param selection Package names mapped to the label to show until Play details arrive.
     */
    suspend fun setTracked(candidates: Set<String>, selection: Map<String, String>) = update { list ->
        val kept = list.filter { it.packageName !in candidates || it.packageName in selection }
        val known = kept.map { it.packageName }.toSet()
        kept + selection.filterKeys { it !in known }.map { (packageName, label) -> TrackedApp(packageName, label) }
    }

    suspend fun untrack(packageName: String) = update { list -> list.filterNot { it.packageName == packageName } }

    suspend fun updateFromPlay(details: List<PlayApp>, checked: Set<String>, now: Long = System.currentTimeMillis()) =
        update { list -> mergePlayDetails(list, details, checked, now) }

    suspend fun markNotified(packageName: String, versionCode: Long) = update { list ->
        list.map { if (it.packageName == packageName) it.copy(notifiedVersionCode = versionCode) else it }
    }

    private suspend fun update(transform: (List<TrackedApp>) -> List<TrackedApp>) {
        store.edit { prefs ->
            prefs[APPS] = json.encodeToString(transform(decode(prefs[APPS])).sortedBy { it.name.lowercase() })
        }
    }

    private fun decode(text: String?): List<TrackedApp> =
        text?.let { runCatching { json.decodeFromString<List<TrackedApp>>(it) }.getOrNull() }.orEmpty()

    private companion object {
        val APPS = stringPreferencesKey("apps")
    }
}
