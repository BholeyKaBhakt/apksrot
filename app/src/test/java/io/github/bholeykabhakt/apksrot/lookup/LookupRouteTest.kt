package io.github.bholeykabhakt.apksrot.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookupRouteTest {
    private val pkg = "com.llamalab.automate"
    private val search = ApkMirrorPage.searchUrl(pkg)
    private val cubeSearch = ApkCubePage.searchUrl(pkg)
    private val cubeOld = "https://apkcube.com/automate/com.llamalab.automate/old-versions"

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResource("/lookup/$name")) { "missing fixture $name" }.readText()

    private fun page(vararg builds: FoundBuild, packageName: String? = pkg) = PageBuilds(packageName, builds.toList())

    @Test
    fun `a version goes from APKMirror's search to its release page and stops where it's listed`() {
        val route = LookupRoute(pkg, "1.51.0")

        assertEquals(RouteStep.Open(search), route.start())
        val release = "https://www.apkmirror.com/apk/llamalab/automate-llamalab/automate-1-51-0-release/"
        assertEquals(RouteStep.Open(release), route.next(search, fixture("apkmirror-search.html"), page()))
        assertEquals(RouteStep.Stay(found = true), route.next(release, "", page(FoundBuild("1.51.0", 262))))
        assertTrue(route.finished)
    }

    @Test
    fun `a version missing from the results is opened by its address`() {
        val route = LookupRoute(pkg, "1.49.1")
        route.start()

        assertEquals(
            RouteStep.Open("https://www.apkmirror.com/apk/llamalab/automate-llamalab/automate-1-49-1-release/"),
            route.next(search, fixture("apkmirror-search.html"), page()),
        )
    }

    @Test
    fun `a version APKMirror lacks moves on to APKCube's old versions, then Morphe's link`() {
        val route = LookupRoute(pkg, "1.49.1", hasMorpheLink = true)
        route.start()
        val guessed = (route.next(search, fixture("apkmirror-search.html"), page()) as RouteStep.Open).url

        // The guessed release page doesn't exist
        assertEquals(RouteStep.Open(cubeSearch), route.next(guessed, "", PageBuilds.EMPTY))
        // APKCube's search lands on the app's page
        assertEquals(RouteStep.Open(cubeOld), route.next("https://apkcube.com/automate/com.llamalab.automate", "", page()))
        assertEquals(RouteStep.AskMorphe, route.next(cubeOld, "", page(FoundBuild("1.51.1", 263))))
        assertEquals(RouteStep.Stay(found = false), route.onMorphe(null))
    }

    @Test
    fun `any version starts on APKCube's old versions`() {
        val route = LookupRoute(pkg, versionName = null)

        assertEquals(RouteStep.Open(cubeSearch), route.start())
        assertEquals(RouteStep.Open(cubeOld), route.next("https://apkcube.com/automate/com.llamalab.automate", "", page()))
        assertEquals(RouteStep.Stay(found = true), route.next(cubeOld, "", page(FoundBuild("1.51.1", 263))))
    }

    @Test
    fun `APKCube's search page is waited on until it moves on or a last read finds nothing`() {
        val route = LookupRoute(pkg, versionName = null)
        route.start()

        assertEquals(RouteStep.Wait, route.next(cubeSearch, "<html></html>", page(), final = false))
        assertEquals(RouteStep.Open(search), route.next(cubeSearch, "<html></html>", page(), final = true))
    }

    @Test
    fun `APKCube's search page linking to the app goes on to its old versions`() {
        val route = LookupRoute(pkg, versionName = null)
        route.start()
        val html = """<a href="/automate/com.llamalab.automate">Automate</a>"""

        assertEquals(RouteStep.Open(cubeOld), route.next(cubeSearch, html, page(), final = false))
    }

    @Test
    fun `any version goes past APKCube's app page with its newest build to the full list`() {
        val route = LookupRoute(pkg, versionName = null)
        route.start()
        val app = "https://apkcube.com/automate/com.llamalab.automate"

        assertTrue(!route.settles(app, page(FoundBuild("1.51.1", 263))))
        assertEquals(RouteStep.Open(cubeOld), route.next(app, "", page(FoundBuild("1.51.1", 263))))
        assertTrue(route.settles(cubeOld, page(FoundBuild("1.51.1", 263))))
    }

    @Test
    fun `APKCube's downloader page links to the app's own page`() {
        val route = LookupRoute(pkg, versionName = null)
        route.start()
        val html = """<a href="/automate/com.llamalab.automate/download">Download APK</a>"""

        assertEquals(RouteStep.Open(cubeOld), route.next("https://apkcube.com/apk-downloader?url=$pkg", html, page()))
    }

    @Test
    fun `an app on neither site falls through to Morphe and stops on its page`() {
        val route = LookupRoute(pkg, "1.0", hasMorpheLink = true)
        route.start()

        assertEquals(RouteStep.Open(cubeSearch), route.next(search, "<html></html>", page()))
        assertEquals(RouteStep.AskMorphe, route.next("https://apkcube.com/search?q=$pkg", "", page()))
        val morphe = "https://google.com/search?q=com.llamalab.automate%201.0"
        assertEquals(RouteStep.Open(morphe), route.onMorphe(morphe))
        assertEquals(RouteStep.Stay(found = false), route.next(morphe, "", null))
    }

    @Test
    fun `without a link from Morphe the lookup stops after the sites`() {
        val route = LookupRoute(pkg, "1.0")
        route.start()

        assertEquals(RouteStep.Open(cubeSearch), route.next(search, "<html></html>", page()))
        assertEquals(RouteStep.Stay(found = false), route.next("https://apkcube.com/search?q=$pkg", "", page()))
    }

    @Test
    fun `builds of another app don't count as found`() {
        val route = LookupRoute(pkg, "1.51.0")
        route.start()

        assertEquals(
            RouteStep.Open(cubeSearch),
            route.next("https://www.apkmirror.com/apk/a/b/b-1-51-0-release/", "", page(FoundBuild("1.51.0", 1), packageName = "other.app")),
        )
    }
}
