package io.github.bholeykabhakt.apksrot.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.versionCodeStore by preferencesDataStore(name = "version_codes")

/** Version codes seen per app, by version name: `package -> versionName -> codes`. */
typealias VersionCodeHistory = Map<String, Map<String, List<Long>>>

/**
 * Adds one sighting of [versionName] built as [versionCode], keeping at most [maxVersions]
 * names per package (the most recently added). An app can ship one version name under
 * several codes (per-ABI builds), so every distinct code is kept.
 */
fun VersionCodeHistory.with(
    packageName: String,
    versionName: String,
    versionCode: Long,
    maxVersions: Int = 100,
): VersionCodeHistory {
    if (versionName.isBlank() || versionCode <= 0) return this
    val versions = this[packageName].orEmpty()
    val codes = versions[versionName].orEmpty()
    if (versionCode in codes) return this
    // Re-inserting moves the name to the end, which is what the size cap trims from the front.
    val updated = (versions - versionName) + (versionName to codes + versionCode)
    val capped = if (updated.size > maxVersions) updated.entries.drop(updated.size - maxVersions).associate { it.toPair() } else updated
    return this + (packageName to capped)
}

/**
 * Version name to version code mappings ApkSrot has seen: Play's current version at every
 * lookup, installed apps, and finished downloads.
 *
 * Play serves older versions only by code and keeps no version history, so this is what lets
 * the Morphe helper fetch an older version the patches ask for by name. It fills in over time,
 * and the codes are the ones Play uses for this device.
 */
class VersionCodes(private val context: Context) {
    private val store get() = context.versionCodeStore
    private val json = Json { ignoreUnknownKeys = true }

    /** Known codes of [packageName], by version name. */
    suspend fun of(packageName: String): Map<String, List<Long>> =
        store.data.map { decode(it[HISTORY])[packageName].orEmpty() }.first()

    suspend fun record(packageName: String, versionName: String, versionCode: Long) =
        recordAll(listOf(Triple(packageName, versionName, versionCode)))

    suspend fun recordAll(sightings: List<Triple<String, String, Long>>) {
        if (sightings.isEmpty()) return
        store.edit { prefs ->
            val before = decode(prefs[HISTORY])
            val after = sightings.fold(before) { history, (pkg, name, code) -> history.with(pkg, name, code) }
            if (after != before) prefs[HISTORY] = json.encodeToString(after)
        }
    }

    private fun decode(text: String?): VersionCodeHistory =
        text?.let { runCatching { json.decodeFromString<VersionCodeHistory>(it) }.getOrNull() }.orEmpty()

    private companion object {
        val HISTORY = stringPreferencesKey("history")
    }
}
