package io.github.bholeykabhakt.apksrot.helper

import android.content.Intent

/**
 * A request from Morphe Manager for an original APK, following its public "APK download helper"
 * intent contract (protocol version 2). Morphe checks the package, version and signature of
 * whatever comes back, so nothing here has to be trusted.
 */
data class MorpheRequest(
    val packageName: String,
    val appName: String?,
    /** The version the user picked, or null when any version the patches support will do. */
    val versionName: String?,
    /** Build codes of [versionName] the patches declare; usually empty. */
    val versionCodes: List<Long>,
    /** Every version the patches can patch. */
    val compatibleVersionNames: List<String>,
    /** False when the patches need one plain APK. */
    val allowSplitArchive: Boolean,
    /** The web search Morphe would have opened instead. */
    val fallbackWebUrl: String?,
) {
    companion object {
        const val ACTION = "app.morphe.manager.action.DOWNLOAD_ORIGINAL_APK"

        private const val PREFIX = "app.morphe.manager.extra."
        private const val EXTRA_PACKAGE_NAME = PREFIX + "PACKAGE_NAME"
        private const val EXTRA_APP_NAME = PREFIX + "APP_NAME"
        private const val EXTRA_VERSION_NAME = PREFIX + "VERSION_NAME"
        private const val EXTRA_VERSION_CODES = PREFIX + "VERSION_CODES"
        private const val EXTRA_COMPATIBLE_VERSION_NAMES = PREFIX + "COMPATIBLE_VERSION_NAMES"
        private const val EXTRA_ALLOW_SPLIT_ARCHIVE = PREFIX + "ALLOW_SPLIT_ARCHIVE"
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
                compatibleVersionNames = intent.getStringArrayListExtra(EXTRA_COMPATIBLE_VERSION_NAMES)
                    ?.filter { it.isNotBlank() }?.distinct().orEmpty(),
                allowSplitArchive = intent.getBooleanExtra(EXTRA_ALLOW_SPLIT_ARCHIVE, true),
                fallbackWebUrl = intent.getStringExtra(EXTRA_FALLBACK_WEB_URL)
                    ?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
            )
        }
    }
}
