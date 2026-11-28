package io.github.bholeykabhakt.apksrot.lookup

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Asks Morphe's web search where a version of an app can be found, as Morphe Manager does.
 *
 * `/v2/web-search/<package>~<version>~<abi>` answers with redirects, sometimes through Morphe
 * once more, that end on the download page of that build (APKMirror, APKCube and others), or
 * on a web search when Morphe knows no page.
 */
class MorpheLinks(
    client: OkHttpClient,
    private val userAgent: String,
    private val baseUrl: HttpUrl = DEFAULT_BASE_URL.toHttpUrl(),
) {
    private val client = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    /**
     * The page for [packageName] at [versionName] (any version when null) built for [abi], or
     * null when Morphe can't be reached or points nowhere.
     */
    suspend fun pageFor(packageName: String, versionName: String?, abi: String): String? = withContext(Dispatchers.IO) {
        var url = baseUrl.newBuilder()
            .addPathSegments("v2/web-search")
            .addPathSegment(listOf(packageName, versionName ?: "any", abi).joinToString("~"))
            .build()
        repeat(MAX_HOPS) {
            val next = try {
                redirectOf(url)
            } catch (_: IOException) {
                null
            } ?: return@withContext null
            if (next.host != baseUrl.host) return@withContext next.toString()
            url = next
        }
        null
    }

    private fun redirectOf(url: HttpUrl): HttpUrl? {
        val request = Request.Builder().url(url).head().header("User-Agent", userAgent).build()
        return client.newCall(request).execute().use { response ->
            if (!response.isRedirect) return null
            response.header("Location")?.let(url::resolve)
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.morphe.software/"

        /** Enough for Morphe pointing at itself a few times, while still ending a loop. */
        private const val MAX_HOPS = 5
    }
}
