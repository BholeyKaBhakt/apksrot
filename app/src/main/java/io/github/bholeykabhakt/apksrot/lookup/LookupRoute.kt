package io.github.bholeykabhakt.apksrot.lookup

/** What the automatic lookup does next. */
sealed interface RouteStep {
    data class Open(val url: String) : RouteStep

    /** Follow the web-search link Morphe sent, then go on with [LookupRoute.onMorphe]. */
    data object AskMorphe : RouteStep

    /** Nothing to go on yet, as on a page about to move on by itself: read it again later. */
    data object Wait : RouteStep

    /** Stop on the page shown. [found] tells whether it lists what was asked for. */
    data class Stay(val found: Boolean) : RouteStep
}

/**
 * Finds the page that lists a version's code, starting from nothing but the package name.
 *
 * - For a version: APKMirror's search, then that version's release page, which lists the code
 *   of every variant. Failing that, APKCube's list of old versions.
 * - For any version: APKCube's list of old versions, which covers everything it has, then
 *   APKMirror's newest release.
 * - Last, when Morphe sent its web-search link with the request ([hasMorpheLink]), the page that
 *   link leads to.
 *
 * Each page is read before the next step is chosen, so a site that lacks the app or the version
 * hands over to the next one.
 */
class LookupRoute(
    private val packageName: String,
    private val versionName: String?,
    hasMorpheLink: Boolean = false,
) {

    private enum class Source { APKMIRROR, APKCUBE, MORPHE }

    private val sources =
        (if (versionName != null) listOf(Source.APKMIRROR, Source.APKCUBE) else listOf(Source.APKCUBE, Source.APKMIRROR)) +
            listOfNotNull(Source.MORPHE.takeIf { hasMorpheLink })
    private var source = 0
    private val opened = mutableSetOf<String>()

    /** True once the route has stopped, found or not. */
    var finished = false
        private set

    fun start(): RouteStep = begin()

    /**
     * The next step after reading [url], which [page] is what it lists.
     *
     * @param final Whether this is the last read of the page, after which waiting is pointless.
     */
    fun next(url: String, html: String, page: PageBuilds?, final: Boolean = true): RouteStep {
        if (finished) return RouteStep.Stay(found = lists(page))
        if (settles(url, page)) return stop(found = true)
        return when (CodeSite.of(url)) {
            CodeSite.APKMIRROR -> fromApkMirror(url, html)
            CodeSite.APKCUBE -> fromApkCube(url, html, final)
            null -> giveUp()
        }
    }

    /** Stops on a page that turned out to list what was asked for, such as one that filled in late. */
    fun found(): RouteStep = stop(found = true)

    /** Goes on to the page Morphe pointed to, or past Morphe when it had none. */
    fun onMorphe(url: String?): RouteStep = url?.let(::open) ?: giveUp()

    /**
     * Whether the lookup can stop on [url]: it lists what was asked for, and for any version,
     * it isn't an APKCube page with only the newest build when its full list is a step away.
     */
    fun settles(url: String, page: PageBuilds?): Boolean {
        if (!lists(page)) return false
        if (versionName != null || CodeSite.of(url) != CodeSite.APKCUBE) return true
        return ApkCubePage.segments(url).getOrNull(2) == OLD_VERSIONS
    }

    /** Whether [page] lists what was asked for: the version, or any version of the app. */
    private fun lists(page: PageBuilds?): Boolean =
        page != null &&
            (page.packageName == null || page.packageName == packageName) &&
            page.builds.any { versionName == null || it.isVersion(versionName) }

    private fun fromApkMirror(url: String, html: String): RouteStep {
        // A release or variant page without the version, or a missing page: nothing more here
        if (!ApkMirrorPage.isSearch(url)) return giveUp()
        val releases = ApkMirrorPage.searchResults(url, html)
        val release = when {
            releases.isEmpty() -> null
            versionName == null -> releases.first().url
            else -> releases.firstOrNull { it.versionName == versionName }?.url
                ?: releases.firstNotNullOfOrNull { ApkMirrorPage.releaseUrl(it, versionName) }
        }
        return release?.let(::open) ?: giveUp()
    }

    private fun fromApkCube(url: String, html: String, final: Boolean): RouteStep {
        val segments = ApkCubePage.segments(url)
        // The search page sends the browser on to the app's page once it has loaded
        if (segments.firstOrNull() == "search") {
            return ApkCubePage.appLink(html, packageName)?.let { open("https://apkcube.com$it/$OLD_VERSIONS") }
                ?: if (final) giveUp() else RouteStep.Wait
        }
        val appPath = when {
            // The search lands on the app's page, or on its downloader when it has no page yet
            segments.size >= 2 && segments[1] == packageName && segments.getOrNull(2) != OLD_VERSIONS ->
                "/${segments[0]}/${segments[1]}"
            segments.firstOrNull() == "apk-downloader" -> ApkCubePage.appLink(html, packageName)
            else -> null
        }
        return appPath?.let { open("https://apkcube.com$it/$OLD_VERSIONS") } ?: giveUp()
    }

    private fun begin(): RouteStep = when (sources[source]) {
        Source.APKMIRROR -> open(ApkMirrorPage.searchUrl(packageName))
        Source.APKCUBE -> open(ApkCubePage.searchUrl(packageName))
        Source.MORPHE -> RouteStep.AskMorphe
    }

    private fun open(url: String): RouteStep = if (opened.add(url)) RouteStep.Open(url) else giveUp()

    private fun giveUp(): RouteStep {
        source++
        return if (source < sources.size) begin() else stop(found = false)
    }

    private fun stop(found: Boolean): RouteStep {
        finished = true
        return RouteStep.Stay(found)
    }

    private companion object {
        const val OLD_VERSIONS = "old-versions"
    }
}
