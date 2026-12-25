package com.crowleysimon.launcher.testing.robots.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.components.GridTile
import com.crowleysimon.launcher.ui.screens.home.HomeSlot
import com.crowleysimon.launcher.ui.theme.LauncherTheme
import kotlin.math.max
import kotlin.math.pow
import org.junit.Assert.assertTrue

/** Owns themed wallpaper-tile composition, native PixelMap sampling, and plate semantics. */
class GridTileWallpaperChromeRobot(
    driver: ScreenTestHarness,
) : ScreenRobot<ScreenTestHarness>(driver) {
    private var darkTheme by mutableStateOf(false)
    private var focused by mutableStateOf(false)

    fun renderLabels(calendarSlot: HomeSlot, emptySlot: HomeSlot) {
        driver.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (darkTheme) {
                        Configuration.UI_MODE_NIGHT_YES
                    } else {
                        Configuration.UI_MODE_NIGHT_NO
                    }
            }
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                LauncherTheme {
                    Box(modifier = Modifier.size(240.dp).background(Color.Black)) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            GridTile(
                                slot = calendarSlot,
                                focused = false,
                                icon = null,
                                onClick = {},
                                onLongClick = {},
                                modifier = Modifier.weight(1f),
                            )
                            GridTile(
                                slot = emptySlot,
                                focused = false,
                                icon = null,
                                onClick = {},
                                onLongClick = {},
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    fun updateDarkTheme(dark: Boolean) {
        darkTheme = dark
    }

    fun assertLabelPlatesAbsent() {
        driver.withCompose {
            onNodeWithTag("tile-label-plate-6", useUnmergedTree = true).assertDoesNotExist()
        }
        driver.withCompose {
            onNodeWithTag("tile-add-plate-7", useUnmergedTree = true).assertDoesNotExist()
        }
    }

    fun brightestLuminance(tag: String): Float {
        val pixels = driver.withCompose {
            onNodeWithTag(tag, useUnmergedTree = true).captureToImage()
        }.toPixelMap()
        var brightest = 0f
        for (x in 0 until pixels.width) {
            for (y in 0 until pixels.height) {
                brightest = max(brightest, relativeLuminance(pixels[x, y]))
            }
        }
        return brightest
    }

    fun renderFocus(calendarSlot: HomeSlot) {
        driver.setContent {
            LauncherTheme {
                Box(modifier = Modifier.size(240.dp).background(Color.Black)) {
                    GridTile(
                        slot = calendarSlot,
                        focused = focused,
                        icon = null,
                        onClick = {},
                        onLongClick = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    fun updateFocused(value: Boolean) {
        focused = value
    }

    fun assertWallpaperShowsThroughFocusRing() {
        val pixels = driver.withCompose {
            onNodeWithTag("tile-6", useUnmergedTree = true).captureToImage()
        }.toPixelMap()
        // Inside the 4 dp outer padding and 2 dp ring: still wallpaper, not a
        // surfaceContainerHigh fill.
        val inset = driver.withCompose { with(density) { 12.dp.roundToPx() } }
        val pixel = pixels[inset, inset]
        assertTrue(
            "the focused tile must not paint a container over the wallpaper; got $pixel",
            pixel.red < 0.02f && pixel.green < 0.02f && pixel.blue < 0.02f,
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
