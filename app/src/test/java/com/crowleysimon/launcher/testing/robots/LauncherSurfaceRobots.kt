package com.crowleysimon.launcher.testing.robots

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.launcher.ui.LauncherSurface
import com.crowleysimon.launcher.ui.theme.HomePalette
import com.crowleysimon.launcher.ui.theme.LauncherTheme
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** Isolated LauncherSurface composition, retaining the legacy compose rule. */
class LauncherSurfaceRobot : ScreenTestHarness() {
    fun assertHomeUsesOnWallpaperContentColourInEitherTheme() {
        var darkTheme by mutableStateOf(false)
        var actual: Color? = null
        composeRule.setContent {
            val configuration = LocalConfiguration.current
            val uiMode = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()
            val themed = Configuration(configuration).apply {
                this.uiMode = uiMode or if (darkTheme) {
                    Configuration.UI_MODE_NIGHT_YES
                } else {
                    Configuration.UI_MODE_NIGHT_NO
                }
            }
            CompositionLocalProvider(LocalConfiguration provides themed) {
                LauncherTheme {
                    LauncherSurface(onHome = true, wallpaperDim = 0.55f) {
                        actual = LocalContentColor.current
                    }
                }
            }
        }

        for (dark in listOf(false, true)) {
            darkTheme = dark
            composeRule.waitForIdle()
            composeRule.runOnIdle {
                // Home's tile labels live on the wallpaper, not on the light
                // theme's surface, so the content colour never goes dark.
                assertEquals(HomePalette.OnWallpaper, actual)
            }
        }
    }

    fun assertOtherScreensKeepThemeContentColour() {
        var expected: Color? = null
        var actual: Color? = null
        composeRule.setContent {
            LauncherTheme {
                expected = MaterialTheme.colorScheme.onBackground
                LauncherSurface(onHome = false, wallpaperDim = 0.55f) {
                    actual = LocalContentColor.current
                }
            }
        }

        composeRule.runOnIdle { assertEquals(expected, actual) }
    }

    fun assertDimScrimOnlyCoversHome() {
        var onHome by mutableStateOf(true)
        composeRule.setContent {
            LauncherTheme {
                LauncherSurface(onHome = onHome, wallpaperDim = 0.55f) {}
            }
        }

        composeRule.onNodeWithTag("home-scrim").assertExists()

        composeRule.runOnIdle { onHome = false }
        composeRule.onNodeWithTag("home-scrim").assertDoesNotExist()
    }
}

/** Isolated Home status-bar pixels and insets using the original ComponentActivity host. */
class LauncherSurfaceStatusBarRobot : ComposeRobot<
    AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>,
>(createAndroidComposeRule<ComponentActivity>()) {
    fun assertHomePaintsDarkStatusBarScrimOverLightWallpaperAtZeroDim() {
        composeRule.setContent {
            LauncherTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
                    LauncherSurface(onHome = true, wallpaperDim = 0f) {}
                }
            }
        }
        composeRule.waitForIdle()

        val controller = WindowCompat.getInsetsController(
            composeRule.activity.window,
            composeRule.activity.window.decorView,
        )
        assertFalse(
            "Home's status bar sits on its own dark scrim, so the icons stay light at dim 0",
            controller.isAppearanceLightStatusBars,
        )

        val pixels = composeRule.onRoot().captureToImage().toPixelMap()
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
