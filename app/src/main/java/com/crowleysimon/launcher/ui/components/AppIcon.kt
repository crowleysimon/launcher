package com.crowleysimon.launcher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import com.crowleysimon.launcher.settings.IconShape
import com.crowleysimon.launcher.settings.LocalIconShape

/**
 * An app icon, or a monogram tile while the icon is still loading or missing.
 * A missing icon must never leave a blank hole in the grid.
 */
@Composable
fun AppIcon(
    icon: ImageBitmap?,
    label: String,
    size: Dp,
    modifier: Modifier = Modifier,
    iconShape: IconShape = LocalIconShape.current,
) {
    val shape = iconShape.toComposeShape()
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .background(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = shape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
