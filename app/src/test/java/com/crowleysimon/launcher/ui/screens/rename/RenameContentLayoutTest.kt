package com.crowleysimon.launcher.ui.screens.rename

import com.crowleysimon.launcher.testing.robots.rename.RenameContentLayoutRobot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The geometry of [RenameContent]'s root Column.
 *
 * That Column is `fillMaxSize` with a header, a text field and a HintBar, and
 * nothing else in it expands. A Column measures its unweighted children
 * in order, each against whatever height its predecessors have left, so with no
 * weight anywhere the HintBar is laid out directly under the field: floating
 * near the top of a full screen, and squeezed to nothing on the short screen
 * this one makes every time — the field takes the focus on open, so the soft
 * keyboard is up and the bottom of the window is gone.
 *
 * Every assertion here is on measured height and position. A zero-height
 * HintBar still has a semantics node, so `assertExists()` passes with the bar
 * invisible; the existing wiring test in this package did exactly that.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h960dp")
class RenameContentLayoutTest {
    @get:Rule val layout = RenameContentLayoutRobot()

    @Test
    fun `the hint bar keeps its full height on a short screen`() {
        layout.showKeyboardUpViewport()

        assertEquals(
            "the HintBar was measured shorter than the same bar on its own; " +
                "the screen's Column is handing the free height to the bar's " +
                "siblings instead of to them absorbing it",
            layout.referenceBarHeight(),
            layout.screenBarHeight(),
        )
    }

    @Test
    // The binding 200 dp width as well as the 200 dp height: the tightest
    // window the family supports.
    @Config(qualifiers = "w200dp-h960dp")
    fun `the hint bar is not squeezed out of existence`() {
        layout.showExtremeKeyboardUpViewport()

        assertTrue(
            "the HintBar measured ${layout.screenBarHeight()}px tall, so it is gone. " +
                "A Column measures its unweighted children in order, and nothing " +
                "in this one expands, so the bar is left with whatever the header " +
                "and the field did not use.",
            layout.screenBarHeight() > 0,
        )
    }

    @Test
    fun `the hint bar sits at the bottom of a full screen`() {
        layout.showFullViewport()

        val bottom = layout.screenBarBottom()
        val root = layout.rootHeight()
        assertTrue(
            "the HintBar ends at ${"%.0f".format(bottom)} of a root $root tall, " +
                "so it is floating under the save row rather than at the bottom. " +
                "The content above it needs to be the weighted child.",
            bottom >= root - 1f,
        )
    }
}
