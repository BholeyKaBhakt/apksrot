package io.github.bholeykabhakt.apksrot.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.play.PlayApp

/** An app from a Google Play listing, with its price when it isn't free. */
@Composable
fun PlayAppRow(app: PlayApp, onClick: () -> Unit, showDeveloper: Boolean = true) {
    ListItem(
        supportingContent = {
            Text(
                if (showDeveloper) app.developer.ifBlank { app.packageName } else app.packageName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = { AppIcon(app.iconUrl, contentDescription = null, size = 44.dp) },
        trailingContent = { if (!app.isFree) PriceBadge(app.price) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    ) { Text(app.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** A small badge with an app's price, or "Paid" when Play didn't say how much. */
@Composable
fun PriceBadge(price: String, modifier: Modifier = Modifier) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = modifier) {
        Text(
            price.ifBlank { stringResource(R.string.paid) },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
