package com.crowleysimon.launcher.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.ui.screens.home.HomeSlot

/**
 * The fixed 3×3 grid. It is not a lazy list and does not use Compose focus:
 * the screen owns the focused index and routes D-pad and digit keys itself.
 */
@Composable
fun AppGrid(
    slots: List<HomeSlot>,
    focusedIndex: Int,
    iconLoader: suspend (AppEntry) -> ImageBitmap?,
    onFocusChange: (Int) -> Unit,
    onActivate: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    seedingComplete: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        repeat(3) { row ->
            Row(modifier = Modifier.weight(1f)) {
                repeat(3) { column ->
                    val index = row * 3 + column
                    val slot = slots.getOrNull(index)
                    if (slot != null && (slot.entry != null || seedingComplete)) {
                        TileWithIcon(
                            slot = slot,
                            focused = index == focusedIndex,
                            iconLoader = iconLoader,
                            onClick = {
                                onFocusChange(index)
                                onActivate(index)
                            },
                            onLongClick = { onLongPress(index) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun TileWithIcon(
    slot: HomeSlot,
    focused: Boolean,
    iconLoader: suspend (AppEntry) -> ImageBitmap?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entry = slot.entry
    val icon by produceState<ImageBitmap?>(
        initialValue = null,
        entry?.stableId,
        entry?.versionCode,
        entry?.lastUpdateTime,
        entry?.iconRevision,
    ) {
        value = entry?.let { iconLoader(it) }
    }

    GridTile(
        slot = slot,
        focused = focused,
        icon = icon,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
    )
}
