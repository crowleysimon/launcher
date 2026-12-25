package com.crowleysimon.launcher.ui.components

import android.content.Intent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.components.GridTileWallpaperChromeRobot
import com.crowleysimon.launcher.ui.screens.home.HomeSlot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Home is always drawn over the user's dimmed wallpaper. In the light theme the
 * app chrome uses dark text, but the wallpaper itself does not get lighter:
 * labels must stay light, and no plate may be painted behind them. Focus is
 * just the ring, so the wallpaper has to show through the focused tile.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w480dp-h640dp")
class GridTileWallpaperChromeTest {
    @get:Rule
    val harness = ScreenTestHarness()

    private val gridTile = GridTileWallpaperChromeRobot(harness)
    private val calendar = AppEntry(
        packageName = "com.example.calendar",
        activityName = "com.example.calendar.Main",
        label = "Calendar",
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName("com.example.calendar", "com.example.calendar.Main"),
    )
    private val calendarSlot = HomeSlot(6, calendar.packageName, calendar)
    private val emptySlot = HomeSlot(7, null, null)

    @Test
    fun `labels stay light over the wallpaper without a plate in either theme`() {
        gridTile.renderLabels(calendarSlot, emptySlot)

        for (dark in listOf(false, true)) {
            gridTile.updateDarkTheme(dark)
            gridTile.waitForIdle()

            gridTile.assertLabelPlatesAbsent()

            val context = if (dark) "dark" else "light"
            val labelBrightness = gridTile.brightestLuminance("tile-label-6")
            assertTrue(
                "$context theme: the label must stay light over the dark wallpaper; " +
                    "brightest label pixel was $labelBrightness",
                labelBrightness >= 0.5f,
            )
        }
    }

    @Test
    fun `focus is only the ring so the wallpaper shows through the tile`() {
        gridTile.renderFocus(calendarSlot)

        gridTile.updateFocused(true)
        gridTile.waitForIdle()

        gridTile.assertWallpaperShowsThroughFocusRing()
    }
}
