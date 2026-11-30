package io.github.bholeykabhakt.apksrot.selfupdate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppReleaseTest {
    private fun release(tag: String, prerelease: Boolean = false, draft: Boolean = false, apk: Boolean = true) = GitHubRelease(
        tag = tag,
        body = "notes for $tag",
        draft = draft,
        prerelease = prerelease,
        pageUrl = "https://github.com/x/y/releases/tag/$tag",
        assets = if (!apk) emptyList() else listOf(
            GitHubAsset("ApkSrot-${tag.removePrefix("v")}.apk", 100, "https://example.com/$tag.apk", "sha256:ABCDEF"),
            GitHubAsset("ApkSrot-${tag.removePrefix("v")}.apk.sha256", 84, "https://example.com/$tag.apk.sha256"),
        ),
    )

    @Test
    fun ordersVersionsLikeSemver() {
        val order = listOf("1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-beta.2", "1.0.0-beta.10", "1.0.0", "1.0.1", "1.10.0", "2.0.0")
            .map { ReleaseVersion.parse(it)!! }
        assertEquals(order, order.shuffled(java.util.Random(7)).sorted())
        assertEquals(ReleaseVersion.parse("v1.2.3"), ReleaseVersion.parse("1.2.3"))
        assertNull(ReleaseVersion.parse("0.0"))
        assertNull(ReleaseVersion.parse("latest"))
    }

    @Test
    fun picksTheNewestStableReleaseAboveTheInstalledOne() {
        val releases = listOf(release("v1.3.0-beta.1", prerelease = true), release("v1.2.0"), release("v1.1.0"), release("v1.0.0"))
        val found = newestRelease(releases, current = "1.1.0", includePrereleases = false)!!
        assertEquals("1.2.0", found.version)
        assertEquals("https://example.com/v1.2.0.apk", found.apkUrl)
        assertEquals("abcdef", found.sha256)
        assertEquals("https://example.com/v1.2.0.apk.sha256", found.sha256Url)
        assertNull(newestRelease(releases, current = "1.2.0", includePrereleases = false))
    }

    @Test
    fun offersPrereleasesOnlyWhenAsked() {
        val releases = listOf(release("v1.3.0-beta.1", prerelease = true), release("v1.2.0"))
        assertEquals("1.3.0-beta.1", newestRelease(releases, "1.2.0-beta.3", includePrereleases = true)!!.version)
        // The final release beats its own pre-release.
        assertEquals("1.2.0", newestRelease(listOf(release("v1.2.0")), "1.2.0-beta.3", includePrereleases = true)!!.version)
    }

    @Test
    fun skipsDraftsAndReleasesWithoutAnApk() {
        val releases = listOf(release("v2.0.0", draft = true), release("v1.9.0", apk = false), release("v1.5.0"))
        assertEquals("1.5.0", newestRelease(releases, "1.0.0", includePrereleases = false)!!.version)
    }

    @Test
    fun ignoresAnUnparsableInstalledVersion() {
        assertNull(newestRelease(listOf(release("v9.0.0")), "dev", includePrereleases = false))
    }

    @Test
    fun parsesGitHubJson() {
        val json = """[{"tag_name":"v1.1.0","body":"x","draft":false,"prerelease":false,"html_url":"u","extra":1,
            "assets":[{"name":"ApkSrot-1.1.0.apk","size":5,"browser_download_url":"d","digest":"sha256:aa","uploader":{}}]}]"""
        val release = gitHubJson.decodeFromString<List<GitHubRelease>>(json).single().toAppRelease()!!
        assertEquals("1.1.0", release.version)
        assertEquals("aa", release.sha256)
        assertNull(release.sha256Url)
    }

    @Test
    fun turnsReleaseNotesIntoPlainText() {
        val notes = "### Features\n\n- use the build details\n- **bold** `code`\n\n\n\n**Full changelog:** https://x/compare/a...b\n"
        assertEquals("Features\n\n• use the build details\n• bold code", releaseNotesText(notes))
    }
}
