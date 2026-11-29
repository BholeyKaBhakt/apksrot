package io.github.bholeykabhakt.apksrot.helper

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.play.FormFactor
import io.github.bholeykabhakt.apksrot.download.FetchStep
import io.github.bholeykabhakt.apksrot.lookup.LookUpVersionCode
import io.github.bholeykabhakt.apksrot.ui.components.AppIcon
import io.github.bholeykabhakt.apksrot.ui.components.VersionCodeDialog
import io.github.bholeykabhakt.apksrot.util.formatSize

/** The sheet Morphe's request opens over Morphe itself. */
@Composable
fun HelperScreen(
    request: MorpheRequest,
    state: HelperState,
    knownVersions: Map<String, List<Long>>,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDownloadLatest: () -> Unit,
    onDownloadVersionCode: (Long) -> Unit,
    onDownloadVersionCodes: (versionCodes: List<Long>, versionName: String) -> Unit,
    onOpenWebsite: (() -> Unit)?,
) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        AnimatedVisibility(
            visibleState = shown,
            enter = slideInVertically { it } + fadeIn(),
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth(),
            ) {
                Column(
                    Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                ) {
                    Header(request, state)
                    Spacer(Modifier.height(20.dp))
                    AnimatedContent(
                        targetState = state,
                        contentKey = { it::class },
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "helper",
                    ) { current ->
                        when (current) {
                            HelperState.Loading -> Progress(stringResource(R.string.helper_loading), null)
                            is HelperState.Fetching -> Fetching(current, onCancel)
                            is HelperState.Choose -> Choose(
                                request, current, knownVersions, onCancel, onDownloadLatest, onDownloadVersionCode,
                                onDownloadVersionCodes, onOpenWebsite,
                            )
                            is HelperState.Failed -> Failed(current, onCancel, onRetry, onOpenWebsite)
                            is HelperState.Done -> Notice(
                                Icons.Rounded.CheckCircle,
                                MaterialTheme.colorScheme.primary,
                                stringResource(R.string.helper_handing_off),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(request: MorpheRequest, state: HelperState) {
    val app = when (state) {
        is HelperState.Choose -> state.app
        is HelperState.Fetching -> state.app
        is HelperState.Failed -> state.app
        else -> null
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app?.iconUrl.orEmpty(), contentDescription = null, size = 52.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                app?.name ?: request.appName ?: request.packageName,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                request.versionName?.let { stringResource(R.string.helper_requested_version, it) }
                    ?: stringResource(R.string.helper_requested_any),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val build = when (request.formFactor) {
                FormFactor.MOBILE -> null
                FormFactor.TV -> R.string.helper_build_tv
                FormFactor.WEARABLE -> R.string.helper_build_wearable
                FormFactor.AUTOMOTIVE -> R.string.helper_build_automotive
            }
            if (build != null) {
                Text(stringResource(build), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun Fetching(state: HelperState.Fetching, onCancel: () -> Unit) {
    val context = LocalContext.current
    Column {
        Text(
            stringResource(R.string.helper_downloading_version, state.versionLabel),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(12.dp))
        when (val step = state.step) {
            FetchStep.Resolving -> Progress(stringResource(R.string.helper_step_resolving), null)
            FetchStep.Packaging -> Progress(stringResource(R.string.helper_step_packaging), null)
            is FetchStep.Downloading -> Progress(
                stringResource(
                    R.string.helper_step_downloading,
                    context.formatSize(step.progress.downloadedBytes),
                    context.formatSize(step.progress.totalBytes),
                ),
                step.progress.fraction,
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
        }
    }
}

@Composable
private fun Progress(label: String, fraction: Float?) {
    Column {
        if (fraction == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Choose(
    request: MorpheRequest,
    state: HelperState.Choose,
    knownVersions: Map<String, List<Long>>,
    onCancel: () -> Unit,
    onDownloadLatest: () -> Unit,
    onDownloadVersionCode: (Long) -> Unit,
    onDownloadVersionCodes: (versionCodes: List<Long>, versionName: String) -> Unit,
    onOpenWebsite: (() -> Unit)?,
) {
    var askCode by rememberSaveable { mutableStateOf(false) }
    val latest = state.app.versionName
    val lookUp = rememberLauncherForActivityResult(LookUpVersionCode()) { result ->
        result?.let { onDownloadVersionCodes(it.versionCodes, it.versionName) }
    }
    val findCode = {
        lookUp.launch(LookUpVersionCode.Request(request.packageName, state.app.name, request.versionName, request.webSearchUrl))
    }
    Column {
        Text(stringResource(R.string.helper_choose_title, latest), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                state.codesUnavailable -> stringResource(R.string.helper_choose_body_gone, request.versionName.orEmpty())
                request.versionName == null -> stringResource(R.string.helper_choose_body_any)
                else -> stringResource(R.string.helper_choose_body, request.versionName)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        if (state.latestIsCompatible) {
            Notice(Icons.Rounded.Info, MaterialTheme.colorScheme.primary, stringResource(R.string.helper_latest_supported, latest))
        } else {
            Notice(Icons.Rounded.WarningAmber, MaterialTheme.colorScheme.error, stringResource(R.string.helper_latest_unsupported, latest))
        }
        Spacer(Modifier.height(20.dp))
        // Whichever is likelier to give a version the patches support goes first
        if (state.latestIsCompatible) {
            Button(onClick = onDownloadLatest, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.helper_download_version, latest))
            }
            OutlinedButton(onClick = findCode, modifier = Modifier.fillMaxWidth()) { FindCodeLabel() }
        } else {
            Button(onClick = findCode, modifier = Modifier.fillMaxWidth()) { FindCodeLabel() }
            OutlinedButton(onClick = onDownloadLatest, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.helper_download_version, latest))
            }
        }
        OutlinedButton(onClick = { askCode = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.helper_enter_code))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (onOpenWebsite != null) {
                TextButton(onClick = onOpenWebsite) { Text(stringResource(R.string.helper_open_website)) }
            }
            TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
        }
    }
    if (askCode) {
        VersionCodeDialog(
            initial = request.versionCodes.firstOrNull(),
            knownVersions = knownVersions,
            onDismiss = { askCode = false },
            onConfirm = { code ->
                askCode = false
                onDownloadVersionCode(code)
            },
            onLookUp = {
                askCode = false
                findCode()
            },
        )
    }
}

@Composable
private fun FindCodeLabel() {
    Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(stringResource(R.string.helper_find_code))
}

@Composable
private fun Failed(
    state: HelperState.Failed,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpenWebsite: (() -> Unit)?,
) {
    Column {
        Notice(Icons.Rounded.ErrorOutline, MaterialTheme.colorScheme.error, stringResource(R.string.helper_failed_title))
        Spacer(Modifier.height(8.dp))
        Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (onOpenWebsite != null) {
                TextButton(onClick = onOpenWebsite) { Text(stringResource(R.string.helper_open_website)) }
            }
            TextButton(onClick = onCancel) { Text(stringResource(R.string.action_close)) }
            if (state.canRetry) {
                Button(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
            }
        }
    }
}

@Composable
private fun Notice(icon: ImageVector, tint: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
