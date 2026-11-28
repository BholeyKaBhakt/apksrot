package io.github.bholeykabhakt.apksrot.lookup

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Message
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.bholeykabhakt.apksrot.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookupScreen(
    request: LookUpVersionCode.Request,
    state: LookupState,
    supportedAbis: List<String>,
    viewModel: LookupViewModel,
    onClose: () -> Unit,
    onPick: (FoundBuild) -> Unit,
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    BackHandler(enabled = canGoBack) {
        viewModel.onUserNavigation()
        webView?.goBack()
    }
    // Pages the lookup opens by itself
    LaunchedEffect(webView) {
        val view = webView ?: return@LaunchedEffect
        viewModel.navigation.collect { url -> view.loadUrl(url) }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(stringResource(R.string.lookup_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(
                                    request.versionName?.let { stringResource(R.string.lookup_version, it) }
                                        ?: stringResource(R.string.lookup_any_version),
                                    state.currentUrl?.let(CodeSite::hostOf)?.removePrefix("www."),
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.action_close))
                        }
                    },
                    actions = {
                        IconButton(onClick = { webView?.reload() }, enabled = webView != null) {
                            Icon(Icons.Rounded.Refresh, stringResource(R.string.action_reload))
                        }
                    },
                )
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth().height(2.dp).alpha(if (state.loading) 1f else 0f),
                )
            }
        },
        bottomBar = { ResultPanel(request, state, supportedAbis, onPick) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            SitePage(viewModel = viewModel, onWebView = { webView = it }, onCanGoBack = { canGoBack = it })
        }
    }
}

/**
 * The browser view. Pop-ups are refused and the main page may only move where
 * [LookupViewModel.isAllowedPage] lets it, which keeps ad redirects out. Following a link
 * hands the browsing over to the user.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SitePage(
    viewModel: LookupViewModel,
    onWebView: (WebView?) -> Unit,
    onCanGoBack: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val blocked = stringResource(R.string.lookup_blocked)
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { viewContext ->
            WebView(viewContext).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                // With multiple windows on, window.open asks onCreateWindow, which refuses it
                settings.setSupportMultipleWindows(true)
                // The sites' browser check runs in a third-party frame that sets a cookie
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                fun read(view: WebView, url: String, final: Boolean = false) {
                    if (view.isAttachedToWindow) view.evaluateJavascript(PAGE_HTML) { viewModel.onPageHtml(url, it, final) }
                }
                fun readLater(view: WebView, url: String, delay: Long, final: Boolean = false) =
                    view.postDelayed({ if (view.url == url) read(view, url, final) }, delay)

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView, newProgress: Int) = viewModel.onProgress(newProgress)

                    override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?) =
                        false
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val url = request.url
                        if (url.scheme?.lowercase() !in WEB_SCHEMES) return true
                        if (!request.isForMainFrame) return false
                        val allowed = viewModel.isAllowedPage(url.toString())
                        if (request.hasGesture()) {
                            if (allowed) viewModel.onUserNavigation(url.toString())
                            else Toast.makeText(context, blocked, Toast.LENGTH_SHORT).show()
                        }
                        return !allowed
                    }

                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) = viewModel.onPageStarted(url)

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) viewModel.onPageFailed(request.url.toString())
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        viewModel.onPageFinished(url)
                        read(view, url)
                        // A last look, for pages that move on or fill in by themselves
                        readLater(view, url, FINAL_READ_MILLIS, final = true)
                    }

                    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                        onCanGoBack(view.canGoBack())
                        viewModel.onUrlChanged(url)
                        // Single-page sites move to a new page without a load finishing, and
                        // render it once its data arrives, so look twice
                        readLater(view, url, SETTLE_MILLIS)
                        readLater(view, url, FINAL_READ_MILLIS, final = true)
                    }
                }
                onWebView(this)
            }
        },
        onRelease = { view ->
            onWebView(null)
            view.stopLoading()
            view.destroy()
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultPanel(
    request: LookUpVersionCode.Request,
    state: LookupState,
    supportedAbis: List<String>,
    onPick: (FoundBuild) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 6.dp,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            val page = state.page
            val otherApp = page?.packageName?.takeIf { it != request.packageName }
            val builds = remember(page, request.versionName, supportedAbis) {
                page?.builds?.let { rankBuilds(it, request.versionName, supportedAbis) }.orEmpty()
            }
            val searching = state.searching
            when {
                state.failed -> Status(
                    stringResource(R.string.lookup_failed),
                    icon = Icons.Rounded.CloudOff,
                    tint = MaterialTheme.colorScheme.error,
                )
                state.checking -> Status(stringResource(R.string.lookup_checking), working = true)
                searching != null && builds.isEmpty() ->
                    Status(stringResource(R.string.lookup_looking, searching), working = true)
                state.notFound && builds.isEmpty() -> Status(notFoundText(request), icon = Icons.Rounded.SearchOff)
                state.site == null -> Status(stringResource(R.string.lookup_other_site), icon = Icons.Rounded.Info)
                page == null -> Status(stringResource(R.string.lookup_loading), working = true)
                otherApp != null -> Status(
                    stringResource(R.string.lookup_other_app, otherApp),
                    icon = Icons.Rounded.WarningAmber,
                    tint = MaterialTheme.colorScheme.error,
                )
                builds.isEmpty() && state.loading -> Status(stringResource(R.string.lookup_loading), working = true)
                builds.isEmpty() -> Status(stringResource(R.string.lookup_no_codes), icon = Icons.Rounded.Info)
                else -> {
                    if (state.notFound) {
                        Status(notFoundText(request), icon = Icons.Rounded.SearchOff)
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        pluralStringResource(R.plurals.lookup_found, builds.size, builds.size),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        stringResource(if (state.picking) R.string.lookup_picked else R.string.lookup_pick),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 232.dp).verticalScroll(rememberScrollState()),
                    ) {
                        builds.forEach { build ->
                            BuildChip(
                                build = build,
                                isMatch = request.versionName?.let(build::isVersion) == true,
                                runsHere = build.runsOn(supportedAbis),
                                onClick = { onPick(build) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun notFoundText(request: LookUpVersionCode.Request): String =
    request.versionName?.let { stringResource(R.string.lookup_not_found, it) }
        ?: stringResource(R.string.lookup_not_found_any)

@Composable
private fun Status(
    text: String,
    working: Boolean = false,
    icon: ImageVector? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
        when {
            working -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            icon != null -> Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** One build: its version, its code, and what it runs on. Builds for other devices are dimmed. */
@Composable
private fun BuildChip(build: FoundBuild, isMatch: Boolean, runsHere: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isMatch) colors.primaryContainer else colors.surfaceContainerHighest,
        contentColor = if (isMatch) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.alpha(if (runsHere) 1f else 0.55f),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isMatch) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(build.versionName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
            Text(
                build.versionCode.toString(),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            buildDetails(build)?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

/** "arm64 · bundle", or null when the site said neither. */
@Composable
private fun buildDetails(build: FoundBuild): String? {
    val abis = when {
        build.abis.isEmpty() -> null
        build.abis.any { it == "universal" || it == "noarch" } || build.abis.size >= 3 ->
            stringResource(R.string.lookup_universal)
        else -> build.abis.joinToString(" + ") { SHORT_ABIS[it] ?: it }
    }
    val format = when (build.isBundle) {
        true -> stringResource(R.string.lookup_bundle)
        false -> stringResource(R.string.lookup_apk)
        null -> null
    }
    return listOfNotNull(abis, format).joinToString(" · ").ifEmpty { null }
}

private const val PAGE_HTML = "document.documentElement.outerHTML"
private const val SETTLE_MILLIS = 1_000L
private const val FINAL_READ_MILLIS = 3_000L
private val WEB_SCHEMES = setOf("http", "https")
private val SHORT_ABIS = mapOf("arm64-v8a" to "arm64", "armeabi-v7a" to "arm32", "armeabi" to "arm")
