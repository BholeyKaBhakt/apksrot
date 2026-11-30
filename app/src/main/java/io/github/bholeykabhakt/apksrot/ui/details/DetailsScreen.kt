package io.github.bholeykabhakt.apksrot.ui.details

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.AdUnits
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.data.InstalledApp
import io.github.bholeykabhakt.apksrot.play.PlayApp
import io.github.bholeykabhakt.apksrot.ui.components.AppIcon
import io.github.bholeykabhakt.apksrot.util.formatCount
import io.github.bholeykabhakt.apksrot.util.formatSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsScreen(
    viewModel: DetailsViewModel,
    onBack: () -> Unit,
    onOpenDeveloper: (String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val download by viewModel.download.collectAsStateWithLifecycle()
    val tracked by viewModel.tracked.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        viewModel.refreshInstalled()
        onPauseOrDispose {}
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (state.app != null) {
                        IconButton(onClick = viewModel::toggleTracked) {
                            Icon(
                                if (tracked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                stringResource(if (tracked) R.string.details_untrack else R.string.details_track),
                                tint = if (tracked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        }
                    }
                    IconButton(onClick = { context.openInPlayStore(viewModel.packageName) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.details_open_in_play))
                    }
                },
            )
        },
    ) { padding ->
        val app = state.app
        when {
            app != null -> LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                item(key = "header") { Header(app, onOpenDeveloper) }
                item(key = "facts") { Facts(app, edge = 20.dp) }
                item(key = "versions") { Versions(app, state.installed) }
                item(key = "download") {
                    DownloadSection(
                        app = app,
                        download = download,
                        knownVersions = state.knownVersions,
                        onDownloadLatest = viewModel::downloadLatest,
                        onDownloadVersionCode = viewModel::downloadVersionCode,
                        onCancel = viewModel::cancelDownload,
                    )
                }
                if (app.changes.isNotBlank()) {
                    item(key = "changes") {
                        InfoCard(stringResource(R.string.details_whats_new)) { ExpandableHtml(app.changes, collapsedLines = 8) }
                    }
                }
                if (app.description.isNotBlank()) {
                    item(key = "about") {
                        InfoCard(stringResource(R.string.details_about)) { ExpandableHtml(app.description, collapsedLines = 6) }
                    }
                }
            }
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
            ) {
                Text(viewModel.packageName, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    state.error.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = viewModel::load) { Text(stringResource(R.string.action_retry)) }
            }
        }
    }
}

@Composable
private fun Header(app: PlayApp, onOpenDeveloper: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app.iconUrl, contentDescription = null, size = 76.dp)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (app.developer.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClickLabel = stringResource(R.string.details_more_from_developer)) {
                            onOpenDeveloper(app.developer)
                        }
                        .padding(vertical = 2.dp),
                ) {
                    Text(
                        app.developer,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            SelectionContainer {
                Text(
                    app.packageName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class Fact(val icon: ImageVector, val value: String, val description: String)

/**
 * Price, rating, downloads, size, last update, ads and in-app purchases as icon-and-value chips,
 * the way Aurora Store shows them.
 * The row scrolls out to the screen edges, past the list's [edge] padding.
 */
@Composable
private fun Facts(app: PlayApp, edge: Dp) {
    val context = LocalContext.current
    val facts = buildList {
        // First, since ApkSrot can't download a paid app.
        if (!app.isFree) {
            val price = app.price.ifBlank { stringResource(R.string.paid) }
            add(Fact(Icons.Rounded.Sell, price, stringResource(R.string.details_paid, price)))
        }
        app.rating.takeIf { it.isNotBlank() }?.let {
            add(Fact(Icons.Rounded.StarOutline, it, stringResource(R.string.details_rating, it)))
        }
        val downloads = app.installs.takeIf { it > 0 }?.let(::formatCount) ?: app.downloads
        if (downloads.isNotBlank()) {
            add(Fact(Icons.Rounded.Download, downloads, stringResource(R.string.details_downloads, app.downloads.ifBlank { downloads })))
        }
        if (app.size > 0) {
            val size = context.formatSize(app.size)
            add(Fact(Icons.Rounded.InstallMobile, size, stringResource(R.string.details_size, size)))
        }
        app.updatedOn.takeIf { it.isNotBlank() }?.let {
            add(Fact(Icons.Rounded.Update, it, stringResource(R.string.details_updated, it)))
        }
        if (app.containsAds) {
            add(Fact(Icons.Rounded.AdUnits, stringResource(R.string.details_ads), stringResource(R.string.details_contains_ads)))
        }
        if (app.inAppPurchases) {
            val label = stringResource(R.string.details_in_app_purchases)
            add(Fact(Icons.Rounded.ShoppingCart, label, label))
        }
    }
    if (facts.isEmpty()) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .layout { measurable, constraints ->
                val bleed = edge.roundToPx()
                val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + 2 * bleed))
                layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
            }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = edge),
    ) {
        facts.forEach { fact ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.clearAndSetSemantics { contentDescription = fact.description },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(fact.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(fact.value, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Versions(app: PlayApp, installed: InstalledApp?) {
    val context = LocalContext.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        VersionRow(
            label = stringResource(R.string.details_on_play),
            version = app.versionName.ifBlank { "—" },
            // Size and date are in the chips under the header.
            detail = stringResource(R.string.version_code_label, app.versionCode).takeIf { app.versionCode > 0 },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        if (installed != null) {
            VersionRow(
                label = stringResource(R.string.details_installed),
                version = installed.versionName.ifBlank { "—" },
                detail = stringResource(R.string.version_code_label, installed.versionCode),
            )
        } else {
            VersionRow(stringResource(R.string.details_installed), stringResource(R.string.details_not_installed), null)
        }
    }
}

@Composable
private fun VersionRow(label: String, version: String, detail: String?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!detail.isNullOrBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(version, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun InfoCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun HtmlText(html: String, maxLines: Int = Int.MAX_VALUE) {
    Text(
        AnnotatedString.fromHtml(html),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ExpandableHtml(html: String, collapsedLines: Int) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.animateContentSize()) {
        HtmlText(html, maxLines = if (expanded) Int.MAX_VALUE else collapsedLines)
        TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
            Text(stringResource(if (expanded) R.string.action_less else R.string.action_more))
        }
    }
}

private fun Context.openInPlayStore(packageName: String) {
    val market = Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri())
    val web = Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$packageName".toUri())
    try {
        startActivity(market)
    } catch (_: ActivityNotFoundException) {
        runCatching { startActivity(web) }
    }
}
