package io.github.bholeykabhakt.apksrot.lookup

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class MorpheLinksTest {
    private val server = MockWebServer()
    private lateinit var links: MorpheLinks

    @Before
    fun setUp() {
        server.start()
        links = MorpheLinks(OkHttpClient(), userAgent = "ApkSrot/test", baseUrl = server.url("/"))
    }

    @After
    fun tearDown() = server.close()

    private fun redirect(location: String) =
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", location).build())

    @Test
    fun `follows Morphe's own redirects to the site page`() = runTest {
        val page = "https://www.apkmirror.com/apk/neatbytes/solid-explorer-file-manager/x-release/x-android-apk-download/"
        redirect("/v2/web-search-fallback/pl.solidexplorer2~3.6.4~arm64-v8a")
        redirect(page)

        assertEquals(page, links.pageFor("pl.solidexplorer2", "3.6.4", "arm64-v8a"))

        val first = server.takeRequest()
        assertEquals("HEAD", first.method)
        assertEquals("/v2/web-search/pl.solidexplorer2~3.6.4~arm64-v8a", first.url.encodedPath)
        assertEquals("ApkSrot/test", first.headers["User-Agent"])
        assertEquals("/v2/web-search-fallback/pl.solidexplorer2~3.6.4~arm64-v8a", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `asks for any version when none is given`() = runTest {
        redirect("https://apkcube.com/youtube/com.google.android.youtube/download")

        links.pageFor("com.google.android.youtube", null, "x86_64")

        assertEquals("/v2/web-search/com.google.android.youtube~any~x86_64", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `no redirect means no page`() = runTest {
        server.enqueue(MockResponse.Builder().code(404).build())

        assertNull(links.pageFor("a.b", "1", "arm64-v8a"))
    }

    @Test
    fun `a redirect loop ends without a page`() = runTest {
        repeat(6) { redirect("/v2/web-search-fallback/a.b~1~arm64-v8a") }

        assertNull(links.pageFor("a.b", "1", "arm64-v8a"))
    }

    @Test
    fun `an unreachable Morphe means no page`() = runTest {
        server.close()

        assertNull(links.pageFor("a.b", "1", "arm64-v8a"))
    }
}
