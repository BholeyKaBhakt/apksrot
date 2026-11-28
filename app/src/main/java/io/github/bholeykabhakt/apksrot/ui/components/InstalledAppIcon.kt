package io.github.bholeykabhakt.apksrot.ui.components

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val iconCache = LruCache<String, ImageBitmap>(128)

/** The launcher icon of an installed app, loaded off the main thread and cached. */
@Composable
fun InstalledAppIcon(packageName: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState(iconCache.get(packageName), packageName) {
        if (value == null) value = withContext(Dispatchers.IO) { context.loadIcon(packageName, pixels) }
    }
    icon?.let { Image(it, contentDescription = null, modifier = modifier.size(size)) }
        ?: AppIcon(url = "", contentDescription = null, modifier = modifier, size = size)
}

private fun Context.loadIcon(packageName: String, pixels: Int): ImageBitmap? = runCatching {
    packageManager.getApplicationIcon(packageName).toBitmap(pixels, pixels).asImageBitmap()
}.getOrNull()?.also { iconCache.put(packageName, it) }
