package io.github.bholeykabhakt.apksrot.helper

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

/**
 * Takes the app's accent color from Morphe's request as the primary color, so the sheet matches
 * the app Morphe shows. The color is lightened or darkened as far as needed to stay readable on
 * the sheet, since a patch bundle's color is chosen for neither light nor dark theme.
 */
@Composable
fun AppAccentTheme(appColor: Int?, content: @Composable () -> Unit) {
    if (appColor == null) return content()
    val scheme = MaterialTheme.colorScheme
    val accented = remember(appColor, scheme) {
        val primary = readableOn(Color(appColor), scheme.surfaceContainerLow)
        scheme.copy(primary = primary, onPrimary = if (primary.luminance() > 0.4f) Color.Black else Color.White)
    }
    MaterialTheme(colorScheme = accented, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content)
}

/** [color], moved toward white on a dark [background] or black on a light one until it reads (3:1). */
internal fun readableOn(color: Color, background: Color): Color {
    val toward = if (background.luminance() < 0.5f) Color.White else Color.Black
    for (step in 0..10) {
        val candidate = lerp(color, toward, step / 10f)
        if (contrast(candidate, background) >= 3f) return candidate
    }
    return toward
}

private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}
