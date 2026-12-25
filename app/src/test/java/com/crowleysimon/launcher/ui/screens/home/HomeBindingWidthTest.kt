package com.crowleysimon.launcher.ui.screens.home

import android.content.Intent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.crowleysimon.launcher.apps.AppEntry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The home grid and its HintBar at the family's binding 200 dp width.
 *
 * The grid guards stop at w270dp-h360dp, so the binding width was only ever
 * reasoned about. At 200 x 320 dp the HintBar stacks its hints one per row and
 * every tile is short. This measures that a label that wraps to its reserve
 * ellipsises inside its tile rather than overflowing it, that the compact Home
 * keeps only its two primary hints there, and that the freed height leaves both
 * the tile icon and the tile itself usable. These are all sizes, so the whole
 * guard runs on the JVM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w200dp-h320dp")
class HomeBindingWidthTest {
    @get:Rule val home = HomeRobot()

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun showBindingWidthContent() = home.showContent(
        HomeUiState(
            slots = List(9) { index ->
                val entry = if (index == 0) {
                    app("com.example.calls", "Call recordings")
                } else {
                    null
                }
                HomeSlot(index = index, assignedPackage = entry?.packageName, entry = entry)
            },
        ),
    )

    @Test
    fun `the grid and hint bar keep their geometry at the binding width`() {
        showBindingWidthContent()

        val iconWidth = home.tileIconWidth(0)
        assertTrue(
            "the tile icon measured ${iconWidth}px wide at the binding width; " +
                "the label reserve collapsed it",
            iconWidth > 0,
        )

        val tile = home.unclippedTileBounds(0)
        val label = home.unclippedLabelBounds(0)
        assertTrue(
            "the wrapped label must ellipsise inside its tile; label $label, tile $tile",
            label.left >= tile.left && label.top >= tile.top &&
                label.right <= tile.right && label.bottom <= tile.bottom,
        )

        val hint = home.unclippedHintBarBounds()
        assertTrue(
            "the hint bar measured ${hint.height} tall at the binding width",
            hint.height > 0.dp,
        )
    }

    @Test
    fun homeCompactsItsHintsAtTheBindingWidth() {
        showBindingWidthContent()

        // Four hints stack one per row at this width, starving the grid. Home
        // keeps its two primary routes and leaves 0/Call to the hardware keys.
        home.assertHintExists("*")
        home.assertHintExists("#")
        home.assertHintDoesNotExist("0")
        home.assertHintDoesNotExist("Call")

        val icon = home.unclippedIconBounds(0)
        assertTrue(
            "the compact hint bar must leave a usable tile icon; it measured ${icon.width} " +
                "wide at 200 x 320 dp",
            icon.width >= 30.dp,
        )

        val tile = home.unclippedTileBounds(0)
        assertTrue(
            "the compact hint bar must leave a usable tile; it measured ${tile.height} " +
                "tall at 200 x 320 dp",
            tile.height >= 58.dp,
        )
    }
}
