package com.crowleysimon.launcher.testing.robots

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.view.WindowCompat

/** Pixel captures and window-inset observations for the real Home scrim. */
class ScrimDimFlowRobot : LauncherAppRobot() {
    val pump = { composeRule.waitForIdle() }

    fun awaitTile(tag: String = "tile-0") {
        composeRule.waitUntilExactlyOneExists(hasTestTag(tag), 5_000)
    }

    fun awaitText(text: String, substring: Boolean = false) {
        composeRule.waitUntilExactlyOneExists(hasText(text, substring = substring), 5_000)
    }

    fun idle() = composeRule.waitForIdle()

    /**
     * A pixel in Home's empty side margin, below the status-bar scrim, as
     * rendered by the real activity. The status-bar strip has its own minimum
     * scrim, and the centre is covered by the middle tile's label plate, so
     * neither can measure the wallpaper dim.
     */
    fun scrimPixel(): Color = composeRule
        .onNodeWithTag("home-scrim")
        .captureToImage()
        .toPixelMap()
        .let { map -> map[2, map.height / 2] }

    /**
     * Where the system clock sits, as rendered by the Home window. Robolectric
     * does not draw the system bars themselves, so this proves the scrim the
     * icons sit on rather than the icons' glyphs.
     */
    fun clockAreaPixel(): Color = composeRule
        .onNodeWithTag("home-scrim")
        .captureToImage()
        .toPixelMap()
        .let { map -> map[8, 8] }

    fun statusBarUsesDarkIcons(): Boolean =
        WindowCompat.getInsetsController(
            composeRule.activity.window,
            composeRule.activity.window.decorView,
        ).isAppearanceLightStatusBars

    fun dispatch(keyCode: Int) {
        dispatchHardware(keyCode)
        composeRule.waitForIdle()
    }

    fun awaitDarkStatusBarIcons() {
        composeRule.waitUntil(5_000) { statusBarUsesDarkIcons() }
    }
}
