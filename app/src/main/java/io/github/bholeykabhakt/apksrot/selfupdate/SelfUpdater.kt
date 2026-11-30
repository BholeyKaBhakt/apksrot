package io.github.bholeykabhakt.apksrot.selfupdate

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.bholeykabhakt.apksrot.BuildConfig
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.data.Settings
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

private val Context.selfUpdateStore by preferencesDataStore(name = "self_update")

/** Where an update of ApkSrot itself is. */
sealed interface InstallState {
    data object Idle : InstallState
    data class Downloading(val fraction: Float) : InstallState
    /** Handed to Android's installer, which may ask the user to confirm. */
    data object Installing : InstallState
    data class Failed(val message: String) : InstallState
}

/**
 * Updates ApkSrot from its GitHub releases: finds a newer release, downloads its APK, checks it
 * against the SHA-256 GitHub publishes and installs it over this app.
 *
 * Only release builds update themselves. The debug build is another package (`.debug`), so a
 * release APK would install next to it instead of over it.
 */
class SelfUpdater(context: Context, private val httpClient: OkHttpClient, private val settings: Settings) {
    private val appContext = context.applicationContext
    private val store get() = appContext.selfUpdateStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    val supported: Boolean = !BuildConfig.DEBUG

    private val current = BuildConfig.VERSION_NAME

    /** The newest release found that is newer than this build, or null. */
    val available: Flow<AppRelease?> = store.data.map { it.release() }

    /** The available release, unless the user put it off on the home screen. */
    val undismissed: Flow<AppRelease?> = store.data.map { prefs -> prefs.release()?.takeIf { it.version != prefs[DISMISSED] } }

    private val _install = MutableStateFlow<InstallState>(InstallState.Idle)
    val install: StateFlow<InstallState> = _install.asStateFlow()

    /** Asks GitHub for a newer release and remembers the answer. Throws [IOException] when offline. */
    suspend fun check(): AppRelease? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPOSITORY/releases?per_page=20")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "ApkSrot/$current")
            .build()
        val releases = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub answered HTTP ${response.code}")
            gitHubJson.decodeFromString<List<GitHubRelease>>(response.body.string())
        }
        // Someone running a pre-release wants the next one; everyone else only stable releases.
        val includePrereleases = ReleaseVersion.parse(current)?.isPrerelease == true
        val release = newestRelease(releases, current, includePrereleases)
        store.edit { prefs ->
            if (release == null) prefs.remove(AVAILABLE) else prefs[AVAILABLE] = gitHubJson.encodeToString(AppRelease.serializer(), release)
            prefs[CHECKED_AT] = System.currentTimeMillis()
        }
        release
    }

    /**
     * Checks again when the last check is older than [maxAgeMillis], quietly: the result shows up
     * in [available]. A release found here counts as announced, since the app shows it.
     */
    suspend fun checkIfStale(maxAgeMillis: Long = STALE_AFTER_MILLIS) {
        if (!supported || !settings.selfUpdateChecks.first()) return
        val checkedAt = store.data.first()[CHECKED_AT] ?: 0
        if (System.currentTimeMillis() - checkedAt < maxAgeMillis) return
        try {
            check()?.let { markNotified(it.version) }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            // Offline or rate-limited: the next check tries again.
        }
    }

    /** Whether [release] still needs a notification. */
    suspend fun needsNotification(release: AppRelease) = store.data.first()[NOTIFIED] != release.version

    suspend fun markNotified(version: String) {
        store.edit { it[NOTIFIED] = version }
    }

    /** Hides the home screen banner for [release]; a newer release shows it again. */
    fun dismiss(release: AppRelease) {
        scope.launch { store.edit { it[DISMISSED] = release.version } }
    }

    /** Downloads, checks and installs [release]. Does nothing while an update is already running. */
    fun update(release: AppRelease) {
        if (job?.isActive == true) return
        job = scope.launch {
            try {
                _install.value = InstallState.Downloading(0f)
                val apk = download(release)
                verify(apk)
                _install.value = InstallState.Installing
                store.edit { it[INSTALLING] = release.version }
                install(apk)
            } catch (exception: CancellationException) {
                _install.value = InstallState.Idle
                throw exception
            } catch (exception: UpdateException) {
                _install.value = InstallState.Failed(exception.message.orEmpty())
            } catch (_: IOException) {
                _install.value = InstallState.Failed(appContext.getString(R.string.self_update_failed_download))
            } catch (_: Exception) {
                // PackageInstaller throws SecurityException or IllegalStateException on a bad session.
                _install.value = InstallState.Failed(appContext.getString(R.string.self_update_failed_install))
            }
        }
    }

    /**
     * Whether this build is the release ApkSrot was installing, which it forgets after answering.
     * Called once Android replaced the app, to tell the user the update went through.
     */
    suspend fun justUpdated(): Boolean {
        File(appContext.cacheDir, CACHE_DIRECTORY).deleteRecursively()
        var updated = false
        store.edit { prefs ->
            updated = prefs[INSTALLING] == current
            prefs.remove(INSTALLING)
        }
        return updated
    }

    /** Called with the installer's answer by [SelfUpdateReceiver]. */
    internal fun onInstallStatus(status: Int, message: String?) {
        if (status != PackageInstaller.STATUS_SUCCESS) scope.launch { store.edit { it.remove(INSTALLING) } }
        _install.value = when (status) {
            PackageInstaller.STATUS_SUCCESS -> InstallState.Idle
            // The user said no on the confirmation dialog.
            PackageInstaller.STATUS_FAILURE_ABORTED -> InstallState.Idle
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                InstallState.Failed(appContext.getString(R.string.self_update_failed_signature))
            PackageInstaller.STATUS_FAILURE_STORAGE -> InstallState.Failed(appContext.getString(R.string.self_update_failed_storage))
            else -> InstallState.Failed(message?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.self_update_failed_install))
        }
    }

    private suspend fun download(release: AppRelease): File {
        val directory = File(appContext.cacheDir, CACHE_DIRECTORY).apply {
            deleteRecursively()
            mkdirs()
        }
        val expected = release.sha256 ?: release.sha256Url?.let { fetchChecksum(it) }
            ?: throw UpdateException(appContext.getString(R.string.self_update_failed_checksum))
        val target = File(directory, "ApkSrot-${release.version}.apk")
        val coroutine = currentCoroutineContext()
        httpClient.newCall(Request.Builder().url(release.apkUrl).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val total = response.body.contentLength().takeIf { it > 0 } ?: release.apkSize
            val digest = MessageDigest.getInstance("SHA-256")
            response.body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    while (true) {
                        coroutine.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        written += read
                        if (total > 0) _install.value = InstallState.Downloading((written.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (actual != expected.lowercase()) {
                target.delete()
                throw UpdateException(appContext.getString(R.string.self_update_failed_checksum))
            }
        }
        return target
    }

    /** The hash in a `sha256sum` line (`<hex>  <file name>`). */
    private fun fetchChecksum(url: String): String? =
        httpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body.string().trim().substringBefore(' ').takeIf { it.length == 64 }
        }

    /**
     * Android refuses an APK signed with another key anyway, but checking first gives a clear
     * reason, and makes sure the file is a newer build of this very app.
     */
    private fun verify(apk: File) {
        val packageManager = appContext.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archive = packageManager.getPackageArchiveInfo(apk.path, flags)
            ?: throw UpdateException(appContext.getString(R.string.self_update_failed_install))
        val installed = packageManager.getPackageInfo(appContext.packageName, 0)
        if (archive.packageName != appContext.packageName ||
            PackageInfoCompat.getLongVersionCode(archive) <= PackageInfoCompat.getLongVersionCode(installed)
        ) {
            throw UpdateException(appContext.getString(R.string.self_update_failed_install))
        }
        if (!archive.signedLikeThisApp(packageManager)) {
            throw UpdateException(appContext.getString(R.string.self_update_failed_signature))
        }
    }

    private fun PackageInfo.signedLikeThisApp(packageManager: PackageManager): Boolean {
        val signers = signingInfo?.apkContentsSigners ?: return false
        return signers.isNotEmpty() && signers.all {
            packageManager.hasSigningCertificate(appContext.packageName, it.toByteArray(), PackageManager.CERT_INPUT_RAW_X509)
        }
    }

    private fun install(apk: File) {
        val installer = appContext.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(appContext.packageName)
            setSize(apk.length())
            // Android 12+ updates an app that updates itself without asking, once the user allowed
            // ApkSrot to install apps.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
            }
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                val status = PendingIntent.getBroadcast(
                    appContext,
                    sessionId,
                    Intent(appContext, SelfUpdateReceiver::class.java),
                    // The installer adds its status to this intent, so it must stay mutable.
                    PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0),
                )
                session.commit(status.intentSender)
            }
        } catch (exception: Exception) {
            runCatching { installer.abandonSession(sessionId) }
            throw exception
        }
    }

    private fun Preferences.release(): AppRelease? =
        this[AVAILABLE]?.let { runCatching { gitHubJson.decodeFromString<AppRelease>(it) }.getOrNull() }
            ?.takeIf { isNewer(it.version) }

    private fun isNewer(version: String): Boolean {
        val installed = ReleaseVersion.parse(current) ?: return false
        return (ReleaseVersion.parse(version) ?: return false) > installed
    }

    private class UpdateException(message: String) : Exception(message)

    companion object {
        const val REPOSITORY = "BholeyKaBhakt/apksrot"
        private const val STALE_AFTER_MILLIS = 6 * 60 * 60 * 1000L
        private const val CACHE_DIRECTORY = "self-update"

        private val AVAILABLE = stringPreferencesKey("available")
        private val CHECKED_AT = longPreferencesKey("checked_at")
        private val NOTIFIED = stringPreferencesKey("notified")
        private val DISMISSED = stringPreferencesKey("dismissed")
        private val INSTALLING = stringPreferencesKey("installing")
    }
}
