package com.crowleysimon.launcher.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Home always sits on the dimmed wallpaper, not on the Material surface. Its
 * foreground therefore has to stay readable on the darkest possible scrim even
 * when the rest of the app is in the light theme.
 */
class HomePaletteTest {
    @Test
    fun `home labels keep text contrast on the darkest scrim`() {
        val ratio = contrastRatio(HomePalette.OnWallpaper, Color.Black)
        assertTrue("label-to-scrim contrast is $ratio, expected at least 4.5:1", ratio >= 4.5f)
    }

    @Test
    fun `home muted text keeps text contrast on the darkest scrim`() {
        val ratio = contrastRatio(HomePalette.MutedOnWallpaper, Color.Black)
        assertTrue("muted-to-scrim contrast is $ratio, expected at least 4.5:1", ratio >= 4.5f)
    }

    @Test
    fun `home focus ring keeps non-text contrast on the darkest scrim`() {
        val ratio = contrastRatio(HomePalette.Accent, Color.Black)
        assertTrue("ring-to-scrim contrast is $ratio, expected at least 3:1", ratio >= 3f)
    }

    private fun contrastRatio(first: Color, second: Color): Float {
        val firstLuminance = relativeLuminance(first)
        val secondLuminance = relativeLuminance(second)
        return (max(firstLuminance, secondLuminance) + 0.05f) /
            (min(firstLuminance, secondLuminance) + 0.05f)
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
