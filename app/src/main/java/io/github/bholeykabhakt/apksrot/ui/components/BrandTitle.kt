package io.github.bholeykabhakt.apksrot.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.res.stringResource
import io.github.bholeykabhakt.apksrot.R

/** "Apkस्रोत", with the Devanagari half in the theme's primary colour. */
@Composable
fun BrandTitle(modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleLarge) {
    val title = stringResource(R.string.app_title)
    val split = title.indexOfFirst { it.code in 0x0900..0x097F }.takeIf { it > 0 } ?: title.length
    val primary = MaterialTheme.colorScheme.primary
    Text(
        buildAnnotatedString {
            append(title.substring(0, split))
            withStyle(SpanStyle(color = primary, fontWeight = FontWeight.SemiBold)) { append(title.substring(split)) }
        },
        style = style,
        modifier = modifier,
    )
}
