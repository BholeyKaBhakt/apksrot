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
    private val links = MorpheLinks(OkHttpClient(), userAgent = "ApkSrot/test")

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun redirect(location: String) =
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", location).build())

    /** A web-search link as Morphe Manager sends it, on the mock server. */
    private fun link(build: String = "pl.solidexplorer2~3.6.4~arm64-v8a") = server.url("/v2/web-search/$build").toString()

    @Test
    fun `follows Morphe's own redirects to the site page`() = runTest {
        val page = "https://www.apkmirror.com/apk/neatbytes/solid-explorer-file-manager/x-release/x-android-apk-download/"
        redirect("/v2/web-search-fallback/pl.solidexplorer2~3.6.4~arm64-v8a")
        redirect(page)

        assertEquals(page, links.follow(link()))

        val first = server.takeRequest()
        assertEquals("HEAD", first.method)
        assertEquals("/v2/web-search/pl.solidexplorer2~3.6.4~arm64-v8a", first.url.encodedPath)
        assertEquals("ApkSrot/test", first.headers["User-Agent"])
        assertEquals("/v2/web-search-fallback/pl.solidexplorer2~3.6.4~arm64-v8a", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `the link is followed exactly as Morphe sent it`() = runTest {
        redirect("https://apkcube.com/x/com.example.tv/download")

        links.follow(server.url("/v2/web-search/com.example.tv~2.0~arm64-v8a~1234~tv").toString())

        assertEquals("/v2/web-search/com.example.tv~2.0~arm64-v8a~1234~tv", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `no redirect means no page`() = runTest {
        server.enqueue(MockResponse.Builder().code(404).build())

        assertNull(links.follow(link()))
    }

    @Test
    fun `a redirect loop ends without a page`() = runTest {
        repeat(6) { redirect("/v2/web-search-fallback/a.b~1~arm64-v8a") }

        assertNull(links.follow(link()))
    }

    @Test
    fun `an unreachable Morphe means no page`() = runTest {
        val url = link()
        server.close()

        assertNull(links.follow(url))
    }

    @Test
    fun `a malformed link means no page`() = runTest {
        assertNull(links.follow("not a url"))
    }
}
