package io.github.bholeykabhakt.apksrot.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.util.compareVersions

/**
 * Asks for a version code to download, offering the versions ApkSrot already knows a code
 * for as one-tap choices.
 *
 * @param knownVersions Codes by version name.
 * @param onLookUp Opens the version code lookup, when there is one to offer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VersionCodeDialog(
    initial: Long?,
    knownVersions: Map<String, List<Long>>,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
    onLookUp: (() -> Unit)? = null,
) {
    var text by rememberSaveable { mutableStateOf(initial?.toString().orEmpty()) }
    val code = text.toLongOrNull()?.takeIf { it > 0 }
    val choices = remember(knownVersions) {
        knownVersions.entries
            .sortedWith { a, b -> compareVersions(b.key, a.key) }
            .flatMap { (name, codes) -> codes.sortedDescending().map { name to it } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.version_code_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.version_code_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (choices.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.version_code_known),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 160.dp),
                    ) {
                        choices.forEach { (name, versionCode) ->
                            SuggestionChip(
                                onClick = { onConfirm(versionCode) },
                                label = { Text(stringResource(R.string.version_code_choice, name, versionCode)) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { value -> text = value.filter(Char::isDigit).take(19) },
                    label = { Text(stringResource(R.string.version_code_field)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { code?.let(onConfirm) }),
                )
                if (onLookUp != null) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = onLookUp) {
                        Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.version_code_look_up))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { code?.let(onConfirm) }, enabled = code != null) {
                Text(stringResource(R.string.action_download))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
