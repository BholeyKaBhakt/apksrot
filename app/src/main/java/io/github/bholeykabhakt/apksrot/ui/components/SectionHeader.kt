package io.github.bholeykabhakt.apksrot.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A small coloured label above a group of list rows, [start] in from the rows' edge. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, start: Dp = 16.dp) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = start, end = 16.dp, top = 20.dp, bottom = 6.dp),
    )
}
