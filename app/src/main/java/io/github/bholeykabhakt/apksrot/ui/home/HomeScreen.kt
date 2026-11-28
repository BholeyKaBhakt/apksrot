package io.github.bholeykabhakt.apksrot.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.notify.Notifications
import io.github.bholeykabhakt.apksrot.ui.components.AppIcon
import io.github.bholeykabhakt.apksrot.ui.components.BrandTitle
import io.github.bholeykabhakt.apksrot.ui.components.InstalledAppIcon

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onSearch: () -> Unit,
    onChooseApps: () -> Unit,
    onSettings: () -> Unit,
    onOpenApp: (String) -> Unit,
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
            when {
                !state.loaded -> Unit
                state.items.isEmpty() -> EmptyState(onChooseApps, onSearch)
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (state.lastChecked > 0) {
                        item(key = "checked") {
                            Text(
                                checkedLabel(state.lastChecked),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp),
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
                    items(state.items, key = { it.app.packageName }) { item ->
                        AppCard(item) { onOpenApp(item.app.packageName) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppCard(item: HomeItem, onClick: () -> Unit) {
    val app = item.app
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (app.iconUrl.isBlank() && item.installed != null) {
                InstalledAppIcon(app.packageName, size = 52.dp)
            } else {
                AppIcon(app.iconUrl, contentDescription = null, size = 52.dp)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(app.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    versionLine(item),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val colors = MaterialTheme.colorScheme
                when {
                    !app.onPlay -> StatusChip(
                        stringResource(R.string.home_chip_not_on_play),
                        Icons.Rounded.CloudOff,
                        colors.surfaceContainerHighest,
                        colors.onSurfaceVariant,
                    )
                    item.updateAvailable -> StatusChip(
                        stringResource(R.string.home_chip_update),
                        Icons.Rounded.NewReleases,
                        colors.primaryContainer,
                        colors.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun versionLine(item: HomeItem): String {
    val app = item.app
    val play = when {
        app.playVersionCode > 0 -> stringResource(R.string.home_play_version, app.playVersionName)
        app.checkedAt == 0L -> stringResource(R.string.home_not_checked)
        else -> null
    }
    val installed = item.installed?.let { stringResource(R.string.home_installed_version, it.versionName) }
    return listOfNotNull(play, installed).joinToString(" · ")
}

@Composable
private fun StatusChip(text: String, icon: ImageVector, container: Color, content: Color) {
    Spacer(Modifier.height(8.dp))
    Surface(shape = CircleShape, color = container, contentColor = content) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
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
private fun EmptyState(onChooseApps: () -> Unit, onSearch: () -> Unit) {
    // A scrollable column keeps pull-to-refresh working on the empty screen.
    LazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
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
