package io.github.bholeykabhakt.apksrot.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bholeykabhakt.apksrot.BuildConfig
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.download.DownloadSaver
import io.github.bholeykabhakt.apksrot.ui.components.AppUpdateCard
import io.github.bholeykabhakt.apksrot.ui.components.ReleaseNotesDialog
import io.github.bholeykabhakt.apksrot.ui.components.SectionHeader
import io.github.bholeykabhakt.apksrot.ui.components.rememberSelfUpdateAction
import io.github.bholeykabhakt.apksrot.updates.UpdateChecks

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val appRelease by viewModel.appRelease.collectAsStateWithLifecycle()
    val appInstall by viewModel.appInstall.collectAsStateWithLifecycle()
    val selfUpdateCheck by viewModel.selfUpdateCheck.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pickInterval by rememberSaveable { mutableStateOf(false) }
    var notesOpen by rememberSaveable { mutableStateOf(false) }
    val updateApp = rememberSelfUpdateAction(viewModel::updateApp)
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::setFolder)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item { SectionHeader(stringResource(R.string.settings_updates), Modifier.padding(start = 4.dp)) }
            item {
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = stringResource(R.string.settings_update_interval),
                        summary = intervalLabel(state.updateIntervalHours),
                        onClick = { pickInterval = true },
                    )
                    SettingRow(
                        icon = Icons.Rounded.Refresh,
                        title = stringResource(R.string.settings_check_now),
                        summary = stringResource(R.string.settings_check_now_body),
                        onClick = {
                            viewModel.checkNow()
                            Toast.makeText(context, R.string.settings_checking, Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.settings_downloads), Modifier.padding(start = 4.dp)) }
            item {
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Rounded.Folder,
                        title = stringResource(R.string.settings_download_folder),
                        summary = state.folderName ?: DownloadSaver.DEFAULT_RELATIVE_PATH.trimEnd('/'),
                        onClick = { pickFolder.launch(null) },
                    )
                    if (state.folderName != null) {
                        SettingRow(
                            icon = Icons.Rounded.Restore,
                            title = stringResource(R.string.settings_default_folder),
                            summary = DownloadSaver.DEFAULT_RELATIVE_PATH.trimEnd('/'),
                            onClick = viewModel::resetFolder,
                        )
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.settings_about), Modifier.padding(start = 4.dp)) }
            appRelease?.let { release ->
                item {
                    Column(Modifier.padding(bottom = 10.dp)) {
                        AppUpdateCard(
                            release = release,
                            install = appInstall,
                            onUpdate = { updateApp(release) },
                            onWhatsNew = { notesOpen = true },
                        )
                    }
                }
            }
            item {
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Rounded.Info,
                        title = stringResource(R.string.settings_version, stringResource(R.string.app_title), BuildConfig.VERSION_NAME),
                        summary = stringResource(R.string.settings_about_body),
                        onClick = null,
                    )
                    if (viewModel.selfUpdateSupported) {
                        SettingRow(
                            icon = Icons.Rounded.SystemUpdate,
                            title = stringResource(R.string.settings_self_update),
                            summary = stringResource(R.string.settings_self_update_body),
                            onClick = { viewModel.setSelfUpdateChecks(!state.selfUpdateChecks) },
                            trailing = { Switch(checked = state.selfUpdateChecks, onCheckedChange = null) },
                        )
                        SettingRow(
                            icon = Icons.Rounded.Update,
                            title = stringResource(R.string.settings_self_update_check),
                            summary = when (selfUpdateCheck) {
                                SelfUpdateCheck.CHECKING -> stringResource(R.string.settings_self_update_checking)
                                SelfUpdateCheck.LATEST -> if (appRelease == null) stringResource(R.string.settings_self_update_latest) else null
                                SelfUpdateCheck.OFFLINE -> stringResource(R.string.settings_self_update_offline)
                                null -> null
                            },
                            onClick = viewModel::checkForAppUpdate,
                        )
                    }
                }
            }
        }
    }

    val release = appRelease
    if (notesOpen && release != null) {
        ReleaseNotesDialog(release, onUpdate = { updateApp(release) }, onDismiss = { notesOpen = false })
    }

    if (pickInterval) {
        IntervalDialog(
            current = state.updateIntervalHours,
            onDismiss = { pickInterval = false },
            onPick = { hours ->
                pickInterval = false
                viewModel.setUpdateInterval(hours)
            },
        )
    }
}

@Composable
private fun intervalLabel(hours: Int): String = when (hours) {
    0 -> stringResource(R.string.settings_interval_off)
    24 -> stringResource(R.string.settings_interval_daily)
    else -> pluralStringResource(R.plurals.settings_interval_hours, hours, hours)
}

@Composable
private fun IntervalDialog(current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_update_interval)) },
        text = {
            Column {
                UpdateChecks.INTERVALS.forEach { hours ->
                    ListItem(
                        leadingContent = { RadioButton(selected = hours == current, onClick = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = hours == current, role = Role.RadioButton) { onPick(hours) },
                    ) { Text(intervalLabel(hours)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Rows of one settings section on a rounded card. */
@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(vertical = 6.dp), content = content)
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    summary: String?,
    onClick: (() -> Unit)?,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        supportingContent = summary?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    ) { Text(title) }
}
