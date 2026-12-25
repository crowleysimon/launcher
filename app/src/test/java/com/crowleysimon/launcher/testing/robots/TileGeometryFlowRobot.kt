package com.crowleysimon.launcher.testing.robots

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** Real-grid tile measurements, retaining the original Dp predicates. */
class TileGeometryFlowRobot : LauncherAppRobot() {
    val pump = { composeRule.waitForIdle() }

    fun awaitCamera() {
        composeRule.waitUntilExactlyOneExists(hasText("1. Camera"), 5_000)
    }

    private fun bounds(tag: String) =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

    fun assertIconAndLabelGeometry() {
        val tile = bounds("tile-0")
        val icon = bounds("tile-icon-0")
        val label = bounds("tile-label-0")

        val iconWidth = icon.right - icon.left
        val tileWidth = tile.right - tile.left
        // The icon asks for 75% of the tile width; at the 270x360 target the
        // height cap shrinks it legitimately, so the width claim is measured
        // on the 480x640 handset (same tolerance as the tier-3 geometry test).
        val ratio = iconWidth.value / tileWidth.value
        assertTrue(
            "icon is $iconWidth of a $tileWidth tile (ratio $ratio)",
            ratio >= 0.65f,
        )
        assertTrue(
            "the label must start below the icon: label top ${label.top}, icon bottom ${icon.bottom}",
            label.top >= icon.bottom - 1.dp,
        )
    }

    fun assertWrappedLabelDoesNotMoveIcons() {
        // Slot 2's label wraps; the two-line reserve keeps both icons on the
        // same line, so the wrapped label only extends downwards.
        val iconShort = bounds("tile-icon-0")
        val iconWrapped = bounds("tile-icon-1")

        assertEquals(
            "icons in the same row must share a top edge",
            iconShort.top.value.toDouble(),
            iconWrapped.top.value.toDouble(),
            1.0,
        )
    }
}
