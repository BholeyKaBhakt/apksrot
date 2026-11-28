package io.github.bholeykabhakt.apksrot.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageParsersTest {

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResource("/lookup/$name")) { "missing fixture $name" }.readText()

    @Test
    fun `an APKMirror variant page gives its own build and the variant's previous ones`() {
        val url = "https://www.apkmirror.com/apk/neatbytes/solid-explorer-file-manager/" +
            "solid-explorer-file-manager-3-6-4-release/solid-explorer-file-manager-3-6-4-android-apk-download/"
        val page = CodeSite.of(url)!!.parse(url, fixture("apkmirror-variant.html"))

        assertEquals("pl.solidexplorer2", page.packageName)
        assertEquals(listOf(306041L, 306061L, 305201L), page.builds.map { it.versionCode })
        assertEquals(
            FoundBuild("3.6.4", 306041, listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"), isBundle = true),
            page.builds[0],
        )
        assertEquals(FoundBuild("3.6.6", 306061, listOf("universal"), isBundle = true), page.builds[1])
        assertEquals("3.5.20", page.builds[2].versionName)
    }

    @Test
    fun `an APKMirror page ignores builds of other apps and versions without a code`() {
        val url = "https://www.apkmirror.com/apk/neatbytes/solid-explorer-file-manager/x-release/x-android-apk-download/"
        val page = ApkMirrorPage.parse(url, fixture("apkmirror-variant.html"))

        assertTrue(page.builds.none { it.versionCode == 200L })
        assertTrue(page.builds.none { it.versionName == "3.6.6" && it.abis.isEmpty() })
    }

    @Test
    fun `an APKMirror release page gives every variant in its table`() {
        val url = "https://www.apkmirror.com/apk/vito-technology/sky-tonight-star-gazer-guide/" +
            "sky-tonight-star-gazer-guide-2-5-3-release/"
        val page = ApkMirrorPage.parse(url, fixture("apkmirror-release.html"))

        assertEquals("com.vitotechnology.sky.tonight.map.star.walk", page.packageName)
        assertEquals(
            listOf(
                FoundBuild("2.5.3", 20503019, listOf("arm64-v8a", "armeabi-v7a"), isBundle = true),
                FoundBuild("2.5.3", 20503024, listOf("armeabi-v7a"), isBundle = false),
            ),
            page.builds,
        )
    }

    @Test
    fun `a page outside an app gives nothing`() {
        val page = ApkMirrorPage.parse("https://www.apkmirror.com/?s=pl.solidexplorer2", fixture("apkmirror-variant.html"))

        assertNull(page.packageName)
        assertTrue(page.builds.isEmpty())
    }

    @Test
    fun `search results give the releases of the first result's app`() {
        val releases = ApkMirrorPage.searchResults(ApkMirrorPage.searchUrl("com.llamalab.automate"), fixture("apkmirror-search.html"))

        assertEquals(
            listOf(
                ApkMirrorPage.Release("1.51.1", "https://www.apkmirror.com/apk/llamalab/automate-llamalab/automate-1-51-1-release/"),
                ApkMirrorPage.Release("1.51.0", "https://www.apkmirror.com/apk/llamalab/automate-llamalab/automate-1-51-0-release/"),
            ),
            releases,
        )
        assertTrue(ApkMirrorPage.isSearch(ApkMirrorPage.searchUrl("com.llamalab.automate")))
        assertTrue(!ApkMirrorPage.isSearch(releases[0].url))
    }

    @Test
    fun `a release page's address follows from another release's`() {
        val known = ApkMirrorPage.Release("1.51.1", "https://www.apkmirror.com/apk/llamalab/automate-llamalab/automate-1-51-1-release/")

        assertEquals(
            "https://www.apkmirror.com/apk/llamalab/automate-llamalab/automate-1-54-0-play-release/",
            ApkMirrorPage.releaseUrl(known, "1.54.0-play"),
        )
    }

    @Test
    fun `an APKCube page loaded in full gives the builds in its payload first`() {
        val url = "https://apkcube.com/youtube/com.google.android.youtube/old-versions"
        val page = CodeSite.of(url)!!.parse(url, fixture("apkcube-old-versions.html"))

        assertEquals("com.google.android.youtube", page.packageName)
        assertEquals(
            listOf(
                FoundBuild("21.45.82", 1561310996, listOf("arm64-v8a"), isBundle = true),
                FoundBuild("21.44.539", 1561310296, listOf("universal"), isBundle = false),
                FoundBuild("21.45.90-EXTENDED", 1561311074, listOf("universal"), isBundle = true),
            ),
            page.builds,
        )
    }

    @Test
    fun `a payload left over from another app's page is ignored`() {
        val url = "https://apkcube.com/another-app/com.example.another/old-versions"
        val page = ApkCubePage.parse(url, fixture("apkcube-old-versions.html"))

        assertEquals("com.example.another", page.packageName)
        assertTrue(page.builds.none { it.versionCode == 1561310296L })
    }

    @Test
    fun `an APKCube page reached inside the site is read from its text`() {
        val url = "https://apkcube.com/youtube/com.google.android.youtube/download?version=21.45.82"
        val page = ApkCubePage.parse(url, fixture("apkcube-download.html"))

        assertEquals("com.google.android.youtube", page.packageName)
        assertEquals(listOf(FoundBuild("21.45.82", 1561310996, listOf("arm64-v8a"), isBundle = true)), page.builds)
    }

    @Test
    fun `the Next payload decodes escapes across pushes`() {
        val html = """<script>self.__next_f.push([1,"a\"b\\c"])</script><script>self.__next_f.push([1,"&d"])</script>"""

        assertEquals("a\"b\\c&d", ApkCubePage.nextPayload(html))
    }

    @Test
    fun `sites are told apart by host`() {
        assertEquals(CodeSite.APKMIRROR, CodeSite.of("https://www.apkmirror.com/apk/a/b/"))
        assertEquals(CodeSite.APKCUBE, CodeSite.of("https://apkcube.com/a/b.c"))
        assertNull(CodeSite.of("https://notapkmirror.com/apk/a/b/"))
        assertNull(CodeSite.of("https://google.com/search?q=apkmirror.com"))
    }
}
