package com.crowleysimon.launcher.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.launcher.apps.AppEntry

/**
 * One all-apps row: icon, label and the slot badge when the app is pinned.
 * The icon loads lazily per composed row so a long list never preloads
 * everything at once.
 */
@Composable
fun AppRow(
    entry: AppEntry,
    pinnedSlot: Int?,
    focused: Boolean,
    iconLoader: suspend (AppEntry) -> ImageBitmap?,
    onClick: (() -> Unit)? = null,
    stateLabel: String? = null,
) {
    val icon by produceState<ImageBitmap?>(
        initialValue = null,
        entry.stableId,
        entry.versionCode,
        entry.lastUpdateTime,
        entry.iconRevision,
    ) {
        value = iconLoader(entry)
    }

    FocusableRow(
        focused = focused,
        modifier = Modifier.semantics { selected = focused },
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(icon = icon, label = entry.label, size = 32.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                text = entry.label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val trailing = stateLabel ?: pinnedSlot?.toString()
            if (trailing != null) {
                Text(
                    text = trailing,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
