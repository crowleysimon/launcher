package com.crowleysimon.launcher.ui.components

import android.content.Intent
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.ui.screens.home.HomeSlot
import com.crowleysimon.launcher.ui.theme.LauncherTheme
import kotlin.math.max
import kotlin.math.pow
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
    @get:Rule val compose = createComposeRule()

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
        var darkTheme by mutableStateOf(false)

        compose.setContent {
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

        for (dark in listOf(false, true)) {
            darkTheme = dark
            compose.waitForIdle()

            compose.onNodeWithTag("tile-label-plate-6", useUnmergedTree = true)
                .assertDoesNotExist()
            compose.onNodeWithTag("tile-add-plate-7", useUnmergedTree = true)
                .assertDoesNotExist()

            val context = if (dark) "dark" else "light"
            val labelBrightness = brightestLuminance("tile-label-6")
            assertTrue(
                "$context theme: the label must stay light over the dark wallpaper; " +
                    "brightest label pixel was $labelBrightness",
                labelBrightness >= 0.5f,
            )
        }
    }

    @Test
    fun `focus is only the ring so the wallpaper shows through the tile`() {
        var focused by mutableStateOf(false)

        compose.setContent {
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

        focused = true
        compose.waitForIdle()

        val pixels = compose.onNodeWithTag("tile-6", useUnmergedTree = true)
            .captureToImage()
            .toPixelMap()
        // Inside the 4 dp outer padding and 2 dp ring, on the right side away
        // from the focused 1–9 corner badge: still wallpaper, not a surface fill.
        val inset = with(compose.density) { 12.dp.roundToPx() }
        val pixel = pixels[pixels.width - inset, inset]
        assertTrue(
            "the focused tile must not paint a container over the wallpaper; got $pixel",
            pixel.red < 0.02f && pixel.green < 0.02f && pixel.blue < 0.02f,
        )
    }

    private fun brightestLuminance(tag: String): Float {
        val pixels = compose.onNodeWithTag(tag, useUnmergedTree = true)
            .captureToImage()
            .toPixelMap()
        var brightest = 0f
        for (x in 0 until pixels.width) {
            for (y in 0 until pixels.height) {
                brightest = max(brightest, relativeLuminance(pixels[x, y]))
            }
        }
        return brightest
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
