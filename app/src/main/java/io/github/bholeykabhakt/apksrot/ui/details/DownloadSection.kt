package io.github.bholeykabhakt.apksrot.ui.details

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.download.DownloadState
import io.github.bholeykabhakt.apksrot.download.DownloadWorker
import io.github.bholeykabhakt.apksrot.lookup.LookUpVersionCode
import io.github.bholeykabhakt.apksrot.notify.Notifications
import io.github.bholeykabhakt.apksrot.play.PlayApp
import io.github.bholeykabhakt.apksrot.ui.components.VersionCodeDialog
import io.github.bholeykabhakt.apksrot.util.formatSize

/** Download buttons, or the progress and result of the app's background download. */
@Composable
fun DownloadSection(
    app: PlayApp,
    download: DownloadState,
    knownVersions: Map<String, List<Long>>,
    onDownloadLatest: () -> Unit,
    onDownloadVersionCode: (versionCode: Long, versionName: String?) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    var askCode by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingName by rememberSaveable { mutableStateOf<String?>(null) }

    fun download(versionCode: Long, versionName: String?) {
        if (versionCode == app.versionCode) onDownloadLatest() else onDownloadVersionCode(versionCode, versionName)
    }

    // Ask for notifications once, on the first download; the download runs either way.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.let { code -> download(code, pendingName) }
        pending = null
        pendingName = null
    }
    fun start(versionCode: Long, versionName: String? = null) {
        if (Notifications.canPost(context) || !Notifications.isRuntimePermission) {
            download(versionCode, versionName)
        } else {
            pending = versionCode
            pendingName = versionName
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val lookUp = rememberLauncherForActivityResult(LookUpVersionCode()) { result ->
        result?.let { start(it.versionCodes.first(), it.versionName) }
    }

    if (!app.isFree) {
        PaidNotice(app.price)
        return
    }

    AnimatedContent(
        targetState = download,
        contentKey = { it is DownloadState.Running },
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "download",
    ) { state ->
        if (state is DownloadState.Running) {
            Progress(state, onCancel)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { start(app.versionCode) },
                        enabled = app.versionCode > 0,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.download_version, app.versionName))
                    }
                    OutlinedButton(onClick = { askCode = true }) {
                        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.download_other_version))
                    }
                }
                when (state) {
                    is DownloadState.Saved -> Result(
                        Icons.Rounded.CheckCircle,
                        MaterialTheme.colorScheme.primary,
                        stringResource(R.string.download_saved, state.location),
                    ) {
                        TextButton(onClick = { context.share(state.uri) }) { Text(stringResource(R.string.action_share)) }
                    }
                    is DownloadState.Failed -> Result(
                        Icons.Rounded.ErrorOutline,
                        MaterialTheme.colorScheme.error,
                        stringResource(R.string.download_failed, state.versionLabel, state.message),
                    )
                    else -> Unit
                }
            }
        }
    }

    if (askCode) {
        VersionCodeDialog(
            initial = null,
            knownVersions = knownVersions,
            onDismiss = { askCode = false },
            onConfirm = { code ->
                askCode = false
                start(code)
            },
            onLookUp = {
                askCode = false
                lookUp.launch(LookUpVersionCode.Request(app.packageName, app.name, versionName = null))
            },
        )
    }
}

/** Paid apps need a purchase on an account, which an anonymous session can't make. */
@Composable
private fun PaidNotice(price: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.download_paid, price.ifBlank { stringResource(R.string.paid) }))
        }
        Text(
            stringResource(R.string.download_paid_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun Progress(state: DownloadState.Running, onCancel: () -> Unit) {
    val context = LocalContext.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 4.dp)) {
            Text(
                stringResource(R.string.helper_downloading_version, state.versionLabel).trim(),
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.height(10.dp))
            val fraction = state.fraction
            if (fraction == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(end = 10.dp))
            } else {
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().padding(end = 10.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (state.phase) {
                        DownloadWorker.PHASE_DOWNLOADING -> stringResource(
                            R.string.helper_step_downloading,
                            context.formatSize(state.downloaded),
                            context.formatSize(state.total),
                        )
                        DownloadWorker.PHASE_PACKAGING -> stringResource(R.string.helper_step_packaging)
                        else -> stringResource(R.string.helper_step_resolving)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    }
}

@Composable
private fun Result(icon: ImageVector, tint: Color, text: String, action: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        action()
    }
}

private fun Context.share(uri: Uri) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/octet-stream")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { startActivity(Intent.createChooser(send, null)) }
}
