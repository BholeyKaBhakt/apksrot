package io.github.bholeykabhakt.apksrot.lookup

import java.net.URI
import java.net.URLEncoder
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Reads version codes off APKMirror pages.
 *
 * - A variant's download page states its own code ("Version: 3.6.4 (306041)"), and lists the
 *   same variant's previous builds with theirs ("3.6.3(306031) for Android 6.0+").
 * - A release page has a table of its variants, each with its code.
 *
 * Builds are kept only when their link stays under the page's own app, so widgets about
 * other apps can't slip in.
 */
object ApkMirrorPage {

    fun parse(url: String, html: String): PageBuilds {
        val document = Jsoup.parse(html, url)
        val appPath = appPath(url) ?: return PageBuilds.EMPTY
        val builds = (thisVariant(document) + variantsTable(document, appPath) + previousBuilds(document, appPath))
            .merged()
        return PageBuilds(packageName(document), builds)
    }

    /** A release in APKMirror's search results: its version and its page. */
    data class Release(val versionName: String, val url: String)

    /** Whether [url] is APKMirror's search, as [searchUrl] makes it. */
    fun isSearch(url: String): Boolean =
        runCatching { URI(url) }.getOrNull()?.rawQuery?.let { SEARCH_QUERY.containsMatchIn(it) } == true

    /** APKMirror's search for [packageName], which lists that app's releases, newest first. */
    fun searchUrl(packageName: String): String =
        "https://www.apkmirror.com/?post_type=app_release&searchtype=apk&s=" + URLEncoder.encode(packageName, "UTF-8")

    /** The releases on a search page, all of the first result's app. */
    fun searchResults(url: String, html: String): List<Release> {
        val document = Jsoup.parse(html, url)
        val releases = document.select(".appRow").mapNotNull { row ->
            val link = row.selectFirst(".appRowTitle a") ?: return@mapNotNull null
            val href = link.absUrl("href").takeIf { appPath(it) != null } ?: return@mapNotNull null
            val slide = row.nextElementSibling()?.takeIf { it.hasClass("infoSlide") }
            val versionName = slide?.let(::versionLine)?.let { SEARCH_VERSION.find(it)?.groupValues?.get(1) }
                ?: link.text().trim().substringAfterLast(' ')
            Release(versionName, href)
        }
        val app = releases.firstOrNull()?.let { appPath(it.url) } ?: return emptyList()
        return releases.filter { appPath(it.url) == app }
    }

    /**
     * The release page of [versionName], worked out from another release's page: APKMirror
     * names them `<app>-<version>-release`, with the version's dots as dashes.
     */
    fun releaseUrl(known: Release, versionName: String): String? {
        val path = runCatching { URI(known.url) }.getOrNull()?.path ?: return null
        val suffix = "-${slug(known.versionName)}-release/"
        if (!path.endsWith(suffix)) return null
        return known.url.substringBefore(path) + path.removeSuffix(suffix) + "-${slug(versionName)}-release/"
    }

    private fun slug(text: String) = text.lowercase().replace(NOT_SLUG, "-").trim('-')

    /** `/apk/<developer>/<app>/`, the prefix every page of one app shares. */
    internal fun appPath(url: String): String? {
        val segments = runCatching { URI(url).path }.getOrNull()?.split('/')?.filter { it.isNotEmpty() } ?: return null
        if (segments.size < 3 || segments[0] != "apk") return null
        return "/apk/${segments[1]}/${segments[2]}/"
    }

    private fun packageName(document: Document): String? {
        document.select(".appspec-value").firstNotNullOfOrNull { PACKAGE.find(it.text())?.groupValues?.get(1) }
            ?.let { return it }
        // Release pages name the package only through the app's Google Play link
        return document.select(".tab-buttons a[href*=play.google.com/store/apps/details]")
            .firstNotNullOfOrNull { PLAY_ID.find(it.attr("href"))?.groupValues?.get(1) }
    }

    /** The variant a download page is about, from its spec rows. */
    private fun thisVariant(document: Document): List<FoundBuild> {
        val specs = document.select(".appspec-value").map { it.text() }
        val version = specs.firstNotNullOfOrNull { SPEC_VERSION.find(it) } ?: return emptyList()
        val abis = specs.firstNotNullOfOrNull { spec -> abisIn(spec).takeIf { it.isNotEmpty() } }.orEmpty()
        val badges = document.select(".site-header-contents .apkm-badge").map { it.text() }
        return listOf(
            FoundBuild(
                versionName = version.groupValues[1],
                versionCode = version.groupValues[2].toLong(),
                abis = abis,
                isBundle = bundleBadge(badges),
            )
        )
    }

    /** A release page's variants, one table row each. */
    private fun variantsTable(document: Document, appPath: String): List<FoundBuild> =
        document.select(".variants-table .table-row").mapNotNull { row ->
            val cells = row.children().filter { it.hasClass("table-cell") }
            val first = cells.firstOrNull() ?: return@mapNotNull null
            val link = first.selectFirst("a.accent_color") ?: return@mapNotNull null
            if (!link.attr("href").startsWith(appPath)) return@mapNotNull null
            val code = first.select("span.colorLightBlack").firstNotNullOfOrNull { it.ownText().trim().toLongOrNull() }
                ?: return@mapNotNull null
            FoundBuild(
                versionName = link.text().trim(),
                versionCode = code,
                abis = cells.getOrNull(1)?.let { abisIn(it.text()) }.orEmpty(),
                isBundle = bundleBadge(first.select(".apkm-badge").map { it.text() }),
            )
        }

    /**
     * Builds listed with their code in a widget, such as a variant's "Previous APKs". Each
     * entry is a title row followed by details whose "Version:" line carries the code.
     */
    private fun previousBuilds(document: Document, appPath: String): List<FoundBuild> =
        document.select(".listWidget").flatMap { widget ->
            val abis = widget.selectFirst(".widgetHeader")?.let { abisIn(it.text()) }.orEmpty()
            widget.select(".infoSlide").mapNotNull { slide ->
                val row = slide.previousElementSibling()?.takeIf { it.hasClass("appRow") } ?: return@mapNotNull null
                val link = row.selectFirst(".appRowTitle a") ?: return@mapNotNull null
                if (!link.attr("href").startsWith(appPath)) return@mapNotNull null
                val version = versionLine(slide)?.let { SLIDE_VERSION.find(it) } ?: return@mapNotNull null
                FoundBuild(
                    versionName = version.groupValues[1],
                    versionCode = version.groupValues[2].toLong(),
                    abis = abis,
                    isBundle = bundleBadge(row.select(".apkm-badge").map { it.text() }),
                )
            }
        }

    private fun versionLine(slide: Element): String? =
        slide.select("p").firstOrNull { it.selectFirst(".infoSlide-name")?.text()?.startsWith("Version") == true }
            ?.selectFirst(".infoSlide-value")?.text()

    private fun bundleBadge(badges: List<String>): Boolean? = when {
        badges.any { it.equals("BUNDLE", ignoreCase = true) } -> true
        badges.any { it.equals("APK", ignoreCase = true) } -> false
        else -> null
    }

    private val PACKAGE = Regex("""Package:\s*([A-Za-z][\w.]*)""")
    private val PLAY_ID = Regex("""[?&]id=([A-Za-z][\w.]*)""")
    private val SPEC_VERSION = Regex("""Version:\s*(\S+)\s*\((\d{1,19})\)""")
    private val SLIDE_VERSION = Regex("""^\s*(\S+?)\s*\((\d{1,19})\)""")
    private val SEARCH_VERSION = Regex("""^\s*(\S+?)(?:\s*\(\d+\))?(?:\s|$)""")
    private val NOT_SLUG = Regex("[^a-z0-9]+")
    private val SEARCH_QUERY = Regex("(^|&)s=")
}
