package io.github.bholeykabhakt.apksrot.lookup

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Follows the web-search link Morphe Manager hands a helper (protocol 3) to the page it points
 * at, as Morphe does when it opens the link itself.
 *
 * The link answers with redirects, sometimes through Morphe once more, that end on the download
 * page of that build (APKMirror, APKCube and others), or on a web search when Morphe knows no
 * page. ApkSrot never builds such a link itself: it only follows the one Morphe sent.
 */
class MorpheLinks(
    client: OkHttpClient,
    private val userAgent: String,
) {
    private val client = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    /** The page [webSearchUrl] leads to, or null when Morphe can't be reached or points nowhere. */
    suspend fun follow(webSearchUrl: String): String? = withContext(Dispatchers.IO) {
        var url = webSearchUrl.toHttpUrlOrNull() ?: return@withContext null
        val morpheHost = url.host
        repeat(MAX_HOPS) {
            val next = try {
                redirectOf(url)
            } catch (_: IOException) {
                null
            } ?: return@withContext null
            if (next.host != morpheHost) return@withContext next.toString()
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

    private companion object {
        /** Enough for Morphe pointing at itself a few times, while still ending a loop. */
        const val MAX_HOPS = 5
    }
}
