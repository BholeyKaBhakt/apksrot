package io.github.bholeykabhakt.apksrot.play

import android.content.Context
import android.os.Build
import android.telephony.TelephonyManager
import com.aurora.gplayapi.PlayClient
import com.aurora.gplayapi.PlayException
import com.aurora.gplayapi.android.NativeDeviceProperties
import com.aurora.gplayapi.device.DeviceProfile
import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.engine.OkHttpEngine
import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.web.WebPlayClient
import io.github.bholeykabhakt.apksrot.data.VersionCodes
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * Google Play, reached without an account.
 *
 * Details and downloads go through Play's anonymous API under this device's own profile, so
 * Play serves the splits that fit this phone. Search uses the public Play website, which the
 * anonymous API does not offer.
 *
 * For a TV ([formFactor]), Play is reached as gplayapi's bundled Android TV profile with this
 * device's ABIs, so it hands out the TV build in splits this device's ABIs pick. Each form
 * factor checks in on its own and keeps its own session.
 *
 * @param versionCodes Where current versions seen are noted, or null to note nothing: codes of a
 *   TV or watch build must not be offered for the phone build of the same package.
 */
class PlayRepository(
    private val context: Context,
    httpClient: OkHttpClient,
    private val versionCodes: VersionCodes?,
    val formFactor: FormFactor = FormFactor.MOBILE,
) {
    private val engine = OkHttpEngine(httpClient)
    private val sessions = StoredPlaySessions(
        file = File(
            context.noBackupFilesDir,
            if (formFactor == FormFactor.MOBILE) "play-session.json" else "play-session-${formFactor.name.lowercase()}.json",
        ),
        engine = engine,
        device = ::deviceProfile,
    )
    private val client = PlayClient(engine, sessions)
    private val web = WebPlayClient(engine, locale = ::webLocale)

    /**
     * The website prices and filters by the `gl` country it is sent, while the anonymous API goes
     * by where the device is. Sending the network's country keeps both lanes in agreement even
     * when the phone's language is set to another region (en-US in India, say).
     */
    private fun webLocale(): Locale {
        val default = Locale.getDefault()
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val country = (telephony?.networkCountryIso ?: telephony?.simCountryIso)
            ?.takeIf { it.length == 2 }?.uppercase(Locale.ROOT)
            ?: return default
        return Locale.Builder().setLanguage(default.language).setRegion(country).build()
    }

    @Volatile
    private var profile: DeviceProfile? = null

    /**
     * The device Play is told about: this one, or for another form factor the bundled profile of
     * that kind of device with this device's ABIs. Reading this device probes the GPU, so it is
     * read once and kept; call it off the main thread.
     *
     * A phone's own profile with a TV's features added is not enough: Play still refuses TV-only
     * apps to it (tested with YouTube for Android TV), so a real TV profile is used.
     */
    fun deviceProfile(): DeviceProfile = profile ?: synchronized(this) {
        profile ?: run {
            val bundled = formFactor.profileId
            if (formFactor == FormFactor.MOBILE || bundled == null) {
                DeviceRegistry.parse(DEVICE_ID, NativeDeviceProperties.read(context))
            } else {
                val properties = checkNotNull(DeviceRegistry.byId(bundled)) { "no bundled profile $bundled" }.toProperties()
                properties.setProperty(PLATFORMS, Build.SUPPORTED_ABIS.joinToString(","))
                DeviceRegistry.parse("$DEVICE_ID-${formFactor.name.lowercase()}", properties)
            }
        }.also { profile = it }
    }

    suspend fun details(packageName: String): PlayApp = withSession {
        client.apps.details(packageName).toPlayApp()
    }.also { remember(listOf(it)) }

    /** Details for several apps at once; apps Play doesn't know are left out. */
    suspend fun details(packageNames: List<String>): List<PlayApp> {
        if (packageNames.isEmpty()) return emptyList()
        return withSession {
            client.apps.details(packageNames).map { it.toPlayApp() }
        }.also { remember(it) }
    }

    /** Play keeps no version history, so every current version seen is noted for later. */
    private suspend fun remember(apps: List<PlayApp>) {
        versionCodes?.recordAll(apps.map { Triple(it.packageName, it.versionName, it.versionCode) })
    }

    /**
     * A publisher's apps. The anonymous API has no developer pages, so this pages through the
     * Play website's `pub:` search, keeping apps whose publisher matches exactly when any do.
     */
    suspend fun developerApps(developer: String, maxPages: Int = 3): List<PlayApp> = withContext(Dispatchers.IO) {
        val query = "pub:\"$developer\""
        var bundle = web.search.results(query)
        val apps = bundle.clusters.flatMap { it.apps }.toMutableList()
        repeat(maxPages - 1) {
            val next = bundle.next ?: return@repeat
            bundle = web.search.next(query, next)
            apps += bundle.clusters.flatMap { it.apps }
        }
        val all = apps.distinctBy { it.packageName }.map { it.toPlayApp() }
        all.filter { it.developer.equals(developer, ignoreCase = true) }.ifEmpty { all }
    }

    suspend fun search(query: String): List<PlayApp> = withContext(Dispatchers.IO) {
        web.search.results(query).clusters
            .flatMap { it.apps }
            .distinctBy { it.packageName }
            .map { it.toPlayApp() }
    }

    /**
     * The APK files Play serves for [versionCode] of [packageName] on this device: the base APK
     * plus whatever config splits it needs. No installed copy is described to Play, so its
     * signature never matters.
     */
    suspend fun resolveFiles(packageName: String, versionCode: Long, offerType: Int): List<AppFile> =
        withSession {
            client.delivery.resolve(
                packageName = packageName,
                versionCode = versionCode,
                offerType = offerType.takeIf { it > 0 } ?: 1,
                patchFormats = emptyList(),
            )
        }

    /** Runs [block] on the IO dispatcher, minting a fresh session once if Play rejects ours. */
    private suspend fun <T> withSession(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (exception: PlayException.Unauthorized) {
            sessions.invalidate()
            block()
        }
    }

    private companion object {
        const val DEVICE_ID = "native"
        const val PLATFORMS = "Platforms"
    }
}
