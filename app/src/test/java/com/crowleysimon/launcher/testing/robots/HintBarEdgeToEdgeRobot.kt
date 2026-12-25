package com.crowleysimon.launcher.testing.robots

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue

/** Owns the real activity's inset dispatch, geometry, and native hint-bar pixels. */
class HintBarEdgeToEdgeRobot(
    driver: LauncherAppRobot,
) : ScreenRobot<LauncherAppRobot>(driver) {
    fun awaitHintBar() {
        driver.withCompose { waitUntilExactlyOneExists(hasText("1. Assign"), 5_000) }
    }

    /**
     * Dispatch onto the decor view because an override composable cannot wrap
     * the real activity's content; keep the original explicit idle boundary.
     */
    fun injectNavigationBarInset(navBarPx: Int) {
        runOnUiThread {
            val decor = driver.activity.window.decorView
            val current = ViewCompat.getRootWindowInsets(decor)
            val builder = if (current != null) {
                WindowInsetsCompat.Builder(current)
            } else {
                WindowInsetsCompat.Builder()
            }
            val insets = builder
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navBarPx))
                .build()
            ViewCompat.dispatchApplyWindowInsets(decor, insets)
        }
        waitForIdle()
    }

    fun assertInsetLanded(navBarPx: Int) {
        val density = driver.activity.resources.displayMetrics.density
        val root = driver.withCompose { onRoot().getUnclippedBoundsInRoot() }
        val lastHint = driver.withCompose { onNodeWithText("Dialer").getUnclippedBoundsInRoot() }
        val gapPx = (root.bottom - lastHint.bottom).value * density
        assertTrue(
            "the injected navigation-bar inset must land: the last hint sits " +
                "${"%.0f".format(gapPx)}px above the root bottom, expected at least ${navBarPx}px",
            gapPx >= navBarPx,
        )
    }

    fun assertBackgroundReachesBottom(navBarPx: Int) {
        val pixels = driver.withCompose { onRoot().captureToImage() }.toPixelMap()
        val centre = pixels.width / 2
        val bottom = pixels[centre, pixels.height - 2]
        // Inset above the bottom edge: inside the hint bar whether or not the
        // bar covers the navigation-bar strip (its text sits above it either
        // way), so this is the bar's own colour.
        val insideTheHintBar = pixels[centre, pixels.height - navBarPx - 2]
        val screenBackground = pixels[pixels.width - 2, 2]

        assertNotEquals(
            "the screen background must be visible somewhere other than the bar",
            screenBackground,
            insideTheHintBar,
        )
        assertEquals(
            "the hint bar's colour must extend down to the bottom of the screen",
            insideTheHintBar,
            bottom,
        )
    }
}
