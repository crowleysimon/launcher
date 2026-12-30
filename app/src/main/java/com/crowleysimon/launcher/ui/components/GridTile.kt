package com.crowleysimon.launcher.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.icons.FamilyIcons
import com.crowleysimon.family.ui.theme.FamilyMotion
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.ui.screens.home.HomeSlot
import com.crowleysimon.launcher.ui.theme.HomePalette

/**
 * One home-grid tile: icon (or a “+”) above a numbered label — “5. Browser”.
 *
 * The icon asks for 75 % of the tile's width, capped by whatever height remains
 * after the two-line label and its gap, and the label reserves two lines even
 * when the name needs one: every tile's block is the same height, so icons keep
 * the same position in every cell and a wrapping label only extends downwards.
 * Focus is the ring alone: the wallpaper stays visible through the focused tile
 * and the ring doubles as the touch feedback, so no ripple is drawn.
 */
@Composable
fun GridTile(
    slot: HomeSlot,
    focused: Boolean,
    icon: ImageBitmap?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    val focusAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = FamilyMotion.fastSpec(),
        label = "tileFocusAlpha",
    )
    val density = LocalDensity.current
    // A soft dark halo keeps the light label readable when the user turns the
    // wallpaper dim off over a bright wallpaper, without painting a plate.
    val textShadow = remember(density) {
        Shadow(
            color = Color.Black.copy(alpha = 0.8f),
            offset = Offset(0f, with(density) { 1.dp.toPx() }),
            blurRadius = with(density) { 3.dp.toPx() },
        )
    }
    val label = stringResource(
        R.string.home_slot_label,
        slot.index + 1,
        slot.entry?.label ?: stringResource(R.string.home_assign),
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("tile-${slot.index}")
            .padding(4.dp)
            .border(width = 2.dp, color = HomePalette.Accent.copy(alpha = focusAlpha), shape = shape)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics { selected = focused }
            .padding(4.dp),
    ) {
        // Leave room for the label (two lines + the gap) before sizing the icon;
        // a fixed fraction would either clip or silently cap the 75 % target.
        // A tile too short for that reserve drops to one label line so the icon
        // stays usable instead of being squeezed to a few dp.
        val labelLineHeight = MaterialTheme.typography.labelMedium.lineHeight
        val labelLines = if (maxHeight < COMPACT_LABEL_BELOW) 1 else 2
        val labelReserve = with(LocalDensity.current) { labelLineHeight.toDp() * labelLines } + ICON_LABEL_GAP
        val heightBudget = maxHeight - labelReserve
        val iconSize = minOf(
            maxWidth * ICON_WIDTH_FRACTION,
            if (heightBudget > 0.dp) heightBudget else (maxHeight - ICON_LABEL_GAP) / 2,
        ).coerceAtLeast(0.dp)

        val entry = slot.entry
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (entry != null) {
                    AppIcon(
                        icon = icon,
                        label = entry.label,
                        size = iconSize,
                        modifier = Modifier.testTag("tile-icon-${slot.index}"),
                    )
                } else {
                    Box(
                        modifier = Modifier.size(iconSize),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = FamilyIcons.Add,
                            contentDescription = null,
                            tint = HomePalette.MutedOnWallpaper,
                            modifier = Modifier
                                .size((iconSize * 0.45f).coerceIn(20.dp, 32.dp))
                                .testTag("tile-add-${slot.index}"),
                        )
                    }
                }
                Spacer(Modifier.height(ICON_LABEL_GAP))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(shadow = textShadow),
                    color = HomePalette.OnWallpaper,
                    minLines = labelLines,
                    maxLines = labelLines,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("tile-label-${slot.index}"),
                )
            }
            if (focusAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(17.dp)
                        .alpha(focusAlpha)
                        .background(HomePalette.Accent, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${slot.index + 1}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF071226),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** The icon asks for 75 % of the tile width; ~108 px on the 480 px screen. */
private const val ICON_WIDTH_FRACTION = 0.75f

private val ICON_LABEL_GAP = 4.dp

/** Below this tile height the two-line label reserve leaves no usable icon. */
private val COMPACT_LABEL_BELOW = 80.dp
