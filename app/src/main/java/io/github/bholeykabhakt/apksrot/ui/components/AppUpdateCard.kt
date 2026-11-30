package io.github.bholeykabhakt.apksrot.ui.components

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.bholeykabhakt.apksrot.BuildConfig
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.selfupdate.AppRelease
import io.github.bholeykabhakt.apksrot.selfupdate.InstallState
import io.github.bholeykabhakt.apksrot.selfupdate.releaseNotesText

/**
 * Wraps [update] so it first gets ApkSrot allowed to install apps. Android's installer drops the
 * update when the user leaves its dialog for that setting, so ApkSrot opens the setting itself and
 * starts the update once the user comes back with it allowed.
 */
@Composable
fun rememberSelfUpdateAction(update: (AppRelease) -> Unit): (AppRelease) -> Unit {
    val context = LocalContext.current
    var waiting by remember { mutableStateOf<AppRelease?>(null) }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val release = waiting
        waiting = null
        if (release != null && context.packageManager.canRequestPackageInstalls()) update(release)
    }
    return { release ->
        if (context.packageManager.canRequestPackageInstalls()) {
            update(release)
        } else {
            waiting = release
            allow.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
        }
    }
}

/** A newer ApkSrot release, with what's new and an Update button that shows its progress. */
@Composable
fun AppUpdateCard(
    release: AppRelease,
    install: InstallState,
    onUpdate: () -> Unit,
    onWhatsNew: () -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
    val busy = install is InstallState.Downloading || install is InstallState.Installing
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.self_update_available, stringResource(R.string.app_title), release.version),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        when (install) {
                            is InstallState.Downloading -> stringResource(R.string.self_update_downloading, (install.fraction * 100).toInt())
                            InstallState.Installing -> stringResource(R.string.self_update_installing)
                            is InstallState.Failed -> install.message
                            InstallState.Idle -> stringResource(R.string.self_update_current, BuildConfig.VERSION_NAME)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (install is InstallState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                if (onDismiss != null && !busy) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, stringResource(R.string.self_update_later)) }
                }
            }
            if (install is InstallState.Downloading) {
                LinearProgressIndicator(
                    progress = { install.fraction },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, end = 8.dp),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                TextButton(onClick = onWhatsNew) { Text(stringResource(R.string.self_update_whats_new)) }
                Button(onClick = onUpdate, enabled = !busy) {
                    Text(stringResource(if (install is InstallState.Failed) R.string.action_retry else R.string.self_update_action))
                }
            }
        }
    }
}

/** The release notes of [release], with a button to update. */
@Composable
fun ReleaseNotesDialog(release: AppRelease, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
        title = { Text(stringResource(R.string.self_update_available, stringResource(R.string.app_title), release.version)) },
        text = {
            Text(
                releaseNotesText(release.notes).ifBlank { stringResource(R.string.self_update_current, BuildConfig.VERSION_NAME) },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            Button(onClick = {
                onDismiss()
                onUpdate()
            }) { Text(stringResource(R.string.self_update_action)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.self_update_later)) } },
    )
}
