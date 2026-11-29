package io.github.bholeykabhakt.apksrot.helper

import android.content.Intent
import io.github.bholeykabhakt.apksrot.play.FormFactor

/**
 * A request from Morphe Manager for an original APK, following its public "APK download helper"
 * intent contract (protocol version 3; a version 2 request simply lacks the newer extras).
 * Morphe checks the package, version and signature of whatever comes back, so nothing here has
 * to be trusted.
 */
data class MorpheRequest(
    val packageName: String,
    val appName: String?,
    /** The version the user picked, or null when any version the patches support will do. */
    val versionName: String?,
    /** Build codes of [versionName] the patches declare; usually empty. */
    val versionCodes: List<Long>,
    /**
     * The one of [versionCodes] built for this device's ABI, when the patches say which. Play
     * lists one build per ABI, so this is the one to try first.
     */
    val deviceVersionCode: Long? = null,
    /** Lowest Android API level [versionName] runs on, when the patches declare it. */
    val minSdk: Int? = null,
    /** Every version the patches can patch. */
    val compatibleVersionNames: List<String>,
    /** The kind of device the build is for. */
    val formFactor: FormFactor = FormFactor.MOBILE,
    /** False when the patches need one plain APK. */
    val allowSplitArchive: Boolean,
    /** The app's accent color from the patches, as an opaque 0xAARRGGBB int. */
    val appColor: Int? = null,
    /**
     * Morphe's web-search link for this build, the page Morphe would open itself. It answers
     * with redirects that end on a download page.
     */
    val webSearchUrl: String? = null,
    /** A plain web search for the app, for when [webSearchUrl] leads nowhere. */
    val fallbackWebUrl: String?,
) {
    /** The page to open when the user would rather get the APK from a website. */
    val websiteUrl: String? get() = webSearchUrl ?: fallbackWebUrl

    companion object {
        const val ACTION = "app.morphe.manager.action.DOWNLOAD_ORIGINAL_APK"

        private const val PREFIX = "app.morphe.manager.extra."
        private const val EXTRA_PACKAGE_NAME = PREFIX + "PACKAGE_NAME"
        private const val EXTRA_APP_NAME = PREFIX + "APP_NAME"
        private const val EXTRA_APP_COLOR = PREFIX + "APP_COLOR"
        private const val EXTRA_VERSION_NAME = PREFIX + "VERSION_NAME"
        private const val EXTRA_VERSION_CODES = PREFIX + "VERSION_CODES"
        private const val EXTRA_DEVICE_VERSION_CODE = PREFIX + "DEVICE_VERSION_CODE"
        private const val EXTRA_MIN_SDK = PREFIX + "MIN_SDK"
        private const val EXTRA_COMPATIBLE_VERSION_NAMES = PREFIX + "COMPATIBLE_VERSION_NAMES"
        private const val EXTRA_FORM_FACTOR = PREFIX + "FORM_FACTOR"
        private const val EXTRA_ALLOW_SPLIT_ARCHIVE = PREFIX + "ALLOW_SPLIT_ARCHIVE"
        private const val EXTRA_WEB_SEARCH_URL = PREFIX + "WEB_SEARCH_URL"
        private const val EXTRA_FALLBACK_WEB_URL = PREFIX + "FALLBACK_WEB_URL"

        private val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")

        /** Reads a request from [intent], or null when it isn't one or names no valid package. */
        fun from(intent: Intent): MorpheRequest? {
            if (intent.action != ACTION) return null
            val packageName = intent.getStringExtra(EXTRA_PACKAGE_NAME)?.trim()
                ?.takeIf { PACKAGE_NAME.matches(it) } ?: return null
            return MorpheRequest(
                packageName = packageName,
                appName = intent.getStringExtra(EXTRA_APP_NAME)?.takeIf { it.isNotBlank() },
                versionName = intent.getStringExtra(EXTRA_VERSION_NAME)?.takeIf { it.isNotBlank() },
                versionCodes = intent.getLongArrayExtra(EXTRA_VERSION_CODES)
                    ?.filter { it > 0 }?.distinct().orEmpty(),
                deviceVersionCode = intent.takeIf { it.hasExtra(EXTRA_DEVICE_VERSION_CODE) }
                    ?.getLongExtra(EXTRA_DEVICE_VERSION_CODE, 0)?.takeIf { it > 0 },
                minSdk = intent.takeIf { it.hasExtra(EXTRA_MIN_SDK) }
                    ?.getIntExtra(EXTRA_MIN_SDK, 0)?.takeIf { it > 0 },
                compatibleVersionNames = intent.getStringArrayListExtra(EXTRA_COMPATIBLE_VERSION_NAMES)
                    ?.filter { it.isNotBlank() }?.distinct().orEmpty(),
                formFactor = FormFactor.fromHelper(intent.getStringExtra(EXTRA_FORM_FACTOR)),
                allowSplitArchive = intent.getBooleanExtra(EXTRA_ALLOW_SPLIT_ARCHIVE, true),
                appColor = intent.takeIf { it.hasExtra(EXTRA_APP_COLOR) }?.getIntExtra(EXTRA_APP_COLOR, 0)
                    ?.let { it or (0xFF shl 24) },
                webSearchUrl = intent.getStringExtra(EXTRA_WEB_SEARCH_URL)?.takeIf(::isWebUrl),
                fallbackWebUrl = intent.getStringExtra(EXTRA_FALLBACK_WEB_URL)?.takeIf(::isWebUrl),
            )
        }

        private fun isWebUrl(url: String) = url.startsWith("https://") || url.startsWith("http://")
    }
}
