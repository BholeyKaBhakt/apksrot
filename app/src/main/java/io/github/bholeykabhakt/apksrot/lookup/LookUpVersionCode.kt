package io.github.bholeykabhakt.apksrot.lookup

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract

/**
 * Opens [LookupActivity] to find a version's code on a download site, and returns the codes it
 * found or the build the user picked.
 */
class LookUpVersionCode : ActivityResultContract<LookUpVersionCode.Request, LookUpVersionCode.Result?>() {

    /**
     * @property versionName The version to look for, or null for any.
     * @property webSearchUrl Morphe's web-search link for the build, when Morphe sent one.
     */
    data class Request(
        val packageName: String,
        val appName: String,
        val versionName: String?,
        val webSearchUrl: String? = null,
    )

    /** @property versionCodes Codes of [versionName], best first, to try in turn. */
    data class Result(val versionName: String, val versionCodes: List<Long>)

    override fun createIntent(context: Context, input: Request): Intent =
        Intent(context, LookupActivity::class.java)
            .putExtra(EXTRA_PACKAGE, input.packageName)
            .putExtra(EXTRA_APP_NAME, input.appName)
            .putExtra(EXTRA_VERSION_NAME, input.versionName)
            .putExtra(EXTRA_WEB_SEARCH_URL, input.webSearchUrl)

    override fun parseResult(resultCode: Int, intent: Intent?): Result? {
        if (resultCode != Activity.RESULT_OK || intent == null) return null
        val versionName = intent.getStringExtra(EXTRA_VERSION_NAME) ?: return null
        val versionCodes = intent.getLongArrayExtra(EXTRA_VERSION_CODES)?.filter { it > 0 }?.takeIf { it.isNotEmpty() }
            ?: return null
        return Result(versionName, versionCodes)
    }

    internal companion object {
        const val EXTRA_PACKAGE = "io.github.bholeykabhakt.apksrot.extra.PACKAGE"
        const val EXTRA_APP_NAME = "io.github.bholeykabhakt.apksrot.extra.APP_NAME"
        const val EXTRA_VERSION_NAME = "io.github.bholeykabhakt.apksrot.extra.VERSION_NAME"
        const val EXTRA_VERSION_CODES = "io.github.bholeykabhakt.apksrot.extra.VERSION_CODES"
        const val EXTRA_WEB_SEARCH_URL = "io.github.bholeykabhakt.apksrot.extra.WEB_SEARCH_URL"

        fun requestFrom(intent: Intent): Request? {
            val packageName = intent.getStringExtra(EXTRA_PACKAGE)?.takeIf { it.isNotBlank() } ?: return null
            return Request(
                packageName = packageName,
                appName = intent.getStringExtra(EXTRA_APP_NAME) ?: packageName,
                versionName = intent.getStringExtra(EXTRA_VERSION_NAME)?.takeIf { it.isNotBlank() },
                webSearchUrl = intent.getStringExtra(EXTRA_WEB_SEARCH_URL)
                    ?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
            )
        }

        /** @param builds Builds of one version, best first. */
        fun resultIntent(builds: List<FoundBuild>): Intent =
            Intent()
                .putExtra(EXTRA_VERSION_NAME, builds.first().versionName)
                .putExtra(EXTRA_VERSION_CODES, builds.map { it.versionCode }.toLongArray())
    }
}
