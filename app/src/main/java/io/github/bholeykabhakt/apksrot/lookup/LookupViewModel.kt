package io.github.bholeykabhakt.apksrot.lookup

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bholeykabhakt.apksrot.container
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * @property currentUrl The page on screen.
 * @property page What the page on screen lists, null until it has been read.
 * @property checking Whether the page on screen is the site's browser check.
 * @property failed Whether the page on screen couldn't load at all, as when offline.
 * @property searching Where the automatic lookup is looking, null once it has stopped.
 * @property notFound Whether the automatic lookup stopped without finding the version.
 * @property picking Whether the lookup found the version and is about to hand it back.
 * @property picked The builds the lookup settled on by itself, to hand back.
 */
data class LookupState(
    val currentUrl: String? = null,
    val loading: Boolean = true,
    val progress: Float = 0f,
    val page: PageBuilds? = null,
    val checking: Boolean = false,
    val failed: Boolean = false,
    val searching: String? = null,
    val notFound: Boolean = false,
    val picking: Boolean = false,
    val picked: List<FoundBuild>? = null,
) {
    val site: CodeSite? get() = currentUrl?.let(CodeSite::of)
}

class LookupViewModel(
    application: Application,
    val request: LookUpVersionCode.Request,
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(LookupState())
    val state: StateFlow<LookupState> = _state.asStateFlow()

    private val _navigation = Channel<String>(Channel.BUFFERED)
    /** Pages the lookup opens by itself, for the browser to load. */
    val navigation: Flow<String> = _navigation.receiveAsFlow()

    /** ABIs this device runs, best first. */
    val supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList()

    private val route = LookupRoute(request.packageName, request.versionName, hasMorpheLink = request.webSearchUrl != null)
    private val routed = mutableSetOf<String>()
    private val openedHosts = mutableSetOf<String>()
    private var steering = true
    private var foundHandled = false

    init {
        follow(route.start())
    }

    /** Whether the main page may move to [url]: a code site, a page the lookup opened, or Google search. */
    fun isAllowedPage(url: String): Boolean {
        if (CodeSite.of(url) != null) return true
        val host = CodeSite.hostOf(url) ?: return false
        return host in openedHosts || host == "google.com" || host.startsWith("www.google.") ||
            host.startsWith("google.") || host.endsWith(".google.com")
    }

    fun onPageStarted(url: String) = _state.update {
        it.copy(currentUrl = url, loading = true, page = null, checking = false, failed = false)
    }

    /** The page on screen couldn't load, so the browser shows its own error page instead. */
    fun onPageFailed(url: String) = _state.update { if (it.currentUrl == url) it.copy(failed = true) else it }

    /** The site moved to [url] without loading a new page, as single-page sites do. */
    fun onUrlChanged(url: String) = _state.update {
        if (it.currentUrl == url) it else it.copy(currentUrl = url, page = null, checking = false)
    }

    fun onProgress(progress: Int) = _state.update { it.copy(progress = progress / 100f) }

    /** A page finished loading, possibly at another address than it started, after a redirect. */
    fun onPageFinished(url: String) = _state.update {
        if (it.currentUrl == url) it.copy(loading = false)
        else it.copy(currentUrl = url, loading = false, page = null, checking = false)
    }

    /**
     * The user followed a link to [url]: the lookup stops steering and leaves the browsing to
     * them. Passing the site's browser check, or reloading the page, doesn't count.
     */
    fun onUserNavigation(url: String? = null) {
        val current = _state.value
        if (current.checking || (url != null && samePage(url, current.currentUrl))) return
        steering = false
        _state.update { it.copy(searching = null, notFound = false, picking = false) }
    }

    /**
     * Reads [url]'s page, given as the JSON string `evaluateJavascript` hands back.
     *
     * @param final Whether this is the last read of the page the browser makes.
     */
    fun onPageHtml(url: String, htmlJson: String?, final: Boolean) {
        viewModelScope.launch {
            val (html, page) = withContext(Dispatchers.Default) {
                val html = htmlJson?.let { runCatching { json.decodeFromString<String?>(it) }.getOrNull() }.orEmpty()
                val site = CodeSite.of(url)
                html to if (html.isEmpty() || site == null) null
                else runCatching { site.parse(url, html) }.getOrDefault(PageBuilds.EMPTY)
            }
            if (_state.value.currentUrl != url) return@launch
            val checking = CHALLENGE_MARKERS.any { it in html }
            _state.update { it.copy(page = page, checking = checking) }
            when {
                // The user took over, or the site's check, an error page or an empty read has
                // nothing to go on
                !steering || checking || _state.value.failed || html.isEmpty() -> Unit
                // Found, even on a page that filled in after it loaded
                route.settles(url, page) -> if (!foundHandled) {
                    foundHandled = true
                    follow(route.found())
                }
                // Each page steers once, after it has loaded, since a read mid-load sees half a page
                !_state.value.loading && routed.add(url) -> follow(route.next(url, html, page, final), url)
            }
        }
    }

    /** @param from The page the step was chosen on, read again later if the step is to wait. */
    private fun follow(step: RouteStep, from: String? = null) {
        when (step) {
            RouteStep.Wait -> from?.let(routed::remove)
            is RouteStep.Open -> {
                CodeSite.hostOf(step.url)?.let(openedHosts::add)
                _state.update { it.copy(searching = sourceOf(step.url)) }
                _navigation.trySend(step.url)
            }
            RouteStep.AskMorphe -> {
                val link = request.webSearchUrl ?: return follow(route.onMorphe(null))
                _state.update { it.copy(searching = MORPHE) }
                viewModelScope.launch {
                    val links = getApplication<Application>().container.morpheLinks
                    follow(route.onMorphe(links.follow(link)))
                }
            }
            is RouteStep.Stay -> {
                _state.update { it.copy(searching = null, notFound = !step.found) }
                if (step.found) pickIfClear()
            }
        }
    }

    /**
     * Hands back the version asked for without asking, when the page lists it in builds this
     * device runs. Several builds of one version go back together, newest first, to be tried in
     * turn.
     */
    private fun pickIfClear() {
        val versionName = request.versionName ?: return
        val builds = _state.value.page?.builds.orEmpty()
            .filter { it.isVersion(versionName) && it.runsOn(supportedAbis) }
            .sortedByDescending { it.versionCode }
        if (builds.isEmpty()) return
        _state.update { it.copy(picking = true) }
        viewModelScope.launch {
            // Long enough to see what was found before the screen closes
            delay(PICK_DELAY_MILLIS)
            _state.update { if (steering) it.copy(picked = builds) else it.copy(picking = false) }
        }
    }

    private companion object {
        val json = Json
        const val MORPHE = "Morphe"
        const val PICK_DELAY_MILLIS = 900L

        /**
         * Only on Cloudflare's "Just a moment…" page, which the browser passes on its own.
         * Normal pages load Cloudflare's challenge-platform script too, so that can't tell.
         */
        val CHALLENGE_MARKERS = listOf("_cf_chl_opt")

        /** Whether [a] and [b] are the same page, whatever their queries say. */
        fun samePage(a: String, b: String?): Boolean =
            b != null && a.substringBefore('?').trimEnd('/') == b.substringBefore('?').trimEnd('/')

        fun sourceOf(url: String): String =
            CodeSite.of(url)?.label ?: CodeSite.hostOf(url)?.removePrefix("www.").orEmpty()
    }
}
