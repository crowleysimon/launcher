package com.crowleysimon.launcher.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.core.view.WindowCompat
import com.crowleysimon.launcher.ui.theme.LauncherTheme
import kotlin.math.pow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Home keeps light status-bar icons in the light theme, but the wallpaper can
 * be bright even when its dim is off. The status-bar strip therefore has its
 * own minimum scrim: at dim 0 a light wallpaper must still be darkened under
 * the clock and battery, while the rest of Home stays undimmed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w270dp-h360dp-notnight")
class LauncherSurfaceStatusBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `home paints a dark status-bar scrim over a light wallpaper at zero dim`() {
        compose.setContent {
            LauncherTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
                    LauncherSurface(onHome = true, wallpaperDim = 0f) {}
                }
            }
        }
        compose.waitForIdle()

        val controller = WindowCompat.getInsetsController(
            compose.activity.window,
            compose.activity.window.decorView,
        )
        assertFalse(
            "Home's status bar sits on its own dark scrim, so the icons stay light at dim 0",
            controller.isAppearanceLightStatusBars,
        )

        val pixels = compose.onRoot().captureToImage().toPixelMap()
        val centre = pixels.width / 2
        val statusBar = pixels[centre, 2]
        val wallpaper = pixels[centre, pixels.height / 2]
        assertTrue(
            "a light wallpaper under the status bar must be darkened at dim 0; got $statusBar",
            relativeLuminance(statusBar) < 0.25f,
        )
        assertTrue(
            "the status-bar scrim must not dim the rest of the wallpaper; got $wallpaper",
            relativeLuminance(wallpaper) > 0.9f,
        )
    }

    private fun relativeLuminance(color: Color): Float {
        fun channel(value: Float): Float = if (value <= 0.04045f) {
            value / 12.92f
        } else {
            ((value + 0.055f) / 1.055f).pow(2.4f)
        }
        return 0.2126f * channel(color.red) +
            0.7152f * channel(color.green) +
            0.0722f * channel(color.blue)
    }
}
