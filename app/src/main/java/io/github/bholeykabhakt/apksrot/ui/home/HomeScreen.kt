package io.github.bholeykabhakt.apksrot.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.download.DownloadState
import io.github.bholeykabhakt.apksrot.notify.Notifications
import io.github.bholeykabhakt.apksrot.ui.components.AppIcon
import io.github.bholeykabhakt.apksrot.ui.components.AppUpdateCard
import io.github.bholeykabhakt.apksrot.ui.components.ReleaseNotesDialog
import io.github.bholeykabhakt.apksrot.ui.components.rememberSelfUpdateAction
import io.github.bholeykabhakt.apksrot.ui.components.BrandTitle
import io.github.bholeykabhakt.apksrot.ui.components.InstalledAppIcon
import io.github.bholeykabhakt.apksrot.ui.components.SectionHeader
import io.github.bholeykabhakt.apksrot.util.formatSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onSearch: () -> Unit,
    onChooseApps: () -> Unit,
    onSettings: () -> Unit,
    onOpenApp: (String) -> Unit,
    showAppUpdate: Boolean = false,
    onAppUpdateShown: () -> Unit = {},
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val appUpdate by viewModel.appUpdate.collectAsStateWithLifecycle()
    val appInstall by viewModel.appInstall.collectAsStateWithLifecycle()
    val appRelease by viewModel.appRelease.collectAsStateWithLifecycle()
    var notesOpen by rememberSaveable { mutableStateOf(false) }
    val updateApp = rememberSelfUpdateAction(viewModel::updateApp)
    LaunchedEffect(showAppUpdate) {
        // From the new-release notification: show what's new right away.
        if (showAppUpdate) {
            notesOpen = true
            onAppUpdateShown()
        }
    }
    val context = LocalContext.current
    var canNotify by remember { mutableStateOf(Notifications.canPost(context)) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = Notifications.canPost(context)
        // Once denied for good, or switched off in settings, the settings page is the only way back
        if (!canNotify) context.openNotificationSettings()
    }
    val snackbar = remember { SnackbarHostState() }
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    LaunchedEffect(Unit) { viewModel.messages.collect { snackbar.showSnackbar(it) } }
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        canNotify = Notifications.canPost(context)
        onPauseOrDispose {}
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { BrandTitle(style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = onSearch) { Icon(Icons.Rounded.Search, stringResource(R.string.home_search)) }
                    IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, stringResource(R.string.settings_title)) }
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            if (state.items.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onChooseApps,
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.home_choose_apps)) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            val update = appUpdate
            val updateCard: @Composable () -> Unit = {
                if (update != null) {
                    AppUpdateCard(
                        release = update,
                        install = appInstall,
                        onUpdate = { updateApp(update) },
                        onWhatsNew = { notesOpen = true },
                        onDismiss = { viewModel.dismissAppUpdate(update) },
                    )
                }
            }
            when {
                !state.loaded -> Unit
                state.items.isEmpty() -> EmptyState(onChooseApps, onSearch, updateCard)
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (update != null) item(key = "app-update") { updateCard() }
                    if (state.lastChecked > 0) {
                        item(key = "checked") {
                            Text(
                                checkedLabel(state.lastChecked),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, top = if (update != null) 8.dp else 0.dp),
                            )
                        }
                    }
                    if (state.checksEnabled && !canNotify) {
                        item(key = "notifications") {
                            NotificationsBanner {
                                if (Notifications.isRuntimePermission) {
                                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    context.openNotificationSettings()
                                }
                            }
                        }
                    }
                    val (updates, others) = state.items.partition { it.updateAvailable }
                    if (updates.isNotEmpty()) {
                        item(key = "updates") {
                            SectionHeader(pluralStringResource(R.plurals.home_section_updates, updates.size, updates.size), start = 4.dp)
                        }
                        items(updates, key = { it.app.packageName }) { item ->
                            val download by remember(item.app.packageName) { viewModel.download(item.app.packageName) }
                                .collectAsStateWithLifecycle(DownloadState.Idle)
                            AppRow(item, onClick = { onOpenApp(item.app.packageName) }) {
                                DownloadButton(download, item.app.playVersionName) { viewModel.downloadLatest(item.app.packageName) }
                            }
                        }
                    }
                    if (others.isNotEmpty()) {
                        if (updates.isNotEmpty()) {
                            item(key = "tracked") { SectionHeader(stringResource(R.string.home_section_tracked), start = 4.dp) }
                        }
                        items(others, key = { it.app.packageName }) { item ->
                            AppRow(item, onClick = { onOpenApp(item.app.packageName) })
                        }
                    }
                }
            }
        }
    }

    val release = appRelease
    if (notesOpen && release != null) {
        ReleaseNotesDialog(release, onUpdate = { updateApp(release) }, onDismiss = { notesOpen = false })
    }
}

/**
 * A tracked app the way Aurora Store lists updates: name, then developer and Play's date, then the
 * version (installed → Play when there is an update) and the download size.
 */
@Composable
private fun AppRow(item: HomeItem, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val app = item.app
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
    ) {
        if (app.iconUrl.isBlank() && item.installed != null) {
            InstalledAppIcon(app.packageName, size = 56.dp)
        } else {
            AppIcon(app.iconUrl, contentDescription = null, size = 56.dp)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(app.developer, app.playUpdatedOn).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { app.packageName },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val version = when {
                !app.onPlay -> stringResource(R.string.home_chip_not_on_play)
                app.playVersionCode <= 0 -> stringResource(R.string.home_not_checked)
                else -> listOfNotNull(
                    item.installed?.takeIf { item.updateAvailable }
                        ?.let { stringResource(R.string.home_version_change, it.versionName, app.playVersionName) }
                        ?: app.playVersionName,
                    context.formatSize(app.playSize).takeIf { app.playSize > 0 },
                ).joinToString(" • ")
            }
            Text(
                version,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** Downloads Play's version in one tap; shows the progress, then that it's saved. */
@Composable
private fun DownloadButton(state: DownloadState, playVersion: String, onDownload: () -> Unit) {
    when {
        state is DownloadState.Running -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            val fraction = state.fraction
            if (fraction != null) {
                CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(28.dp))
            } else {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
        }
        state is DownloadState.Saved && state.versionLabel == playVersion -> FilledTonalButton(onClick = {}, enabled = false) {
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.home_saved))
        }
        else -> FilledTonalButton(onClick = onDownload) { Text(stringResource(R.string.action_download)) }
    }
}

@Composable
private fun NotificationsBanner(onAllow: () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.NotificationsOff, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.home_notifications_off),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAllow) { Text(stringResource(R.string.action_allow)) }
        }
    }
}

private fun Context.openNotificationSettings() {
    runCatching {
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        )
    }
}

/** "Checked just now", or how long ago in Android's words ("Checked 5 minutes ago"). */
@Composable
private fun checkedLabel(checkedAt: Long): String =
    if (System.currentTimeMillis() - checkedAt < DateUtils.MINUTE_IN_MILLIS) {
        stringResource(R.string.home_checked_just_now)
    } else {
        stringResource(R.string.home_checked, DateUtils.getRelativeTimeSpanString(checkedAt).toString().lowercase())
    }

@Composable
private fun EmptyState(onChooseApps: () -> Unit, onSearch: () -> Unit, header: @Composable () -> Unit) {
    // A scrollable column keeps pull-to-refresh working on the empty screen.
    LazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        item { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) { header() } }
        item {
            Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 64.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(88.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.NewReleases,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.home_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = onChooseApps) {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.home_choose_installed))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onSearch) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.home_search_play))
                    }
                }
            }
        }
    }
}
