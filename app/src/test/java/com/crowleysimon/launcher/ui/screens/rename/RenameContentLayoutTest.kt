package com.crowleysimon.launcher.ui.screens.rename

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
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
    @get:Rule val compose = createComposeRule()

    /**
     * The hints the screen shows, so the reference bar below is the same bar.
     * Same labels as the screen's, so nothing here depends on the string
     * resources changing.
     */
    private val hints = listOf(
        Hint("OK", "Save", onClick = null),
        Hint("Back", "Erase", onClick = null),
    )

    /**
     * Renders the screen inside a window [height] tall — a viewport with the
     * keyboard up — followed by an unbounded [HintBar] as the reference for the
     * height the bar really wants. Comparing against a measured reference keeps
     * this test off font metrics: no hardcoded pixel count to go stale.
     */
    private fun setContent(height: Dp) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.height(height)) {
                            RenameContent(
                                state = RenameUiState(installedLabel = "Camera", text = "Cam"),
                                onTextChange = {},
                                onSave = {},
                                onCancel = {},
                            )
                        }
                        HintBar(hints = hints, modifier = Modifier.testTag(REFERENCE_BAR))
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun heightOf(tag: String): Int = compose
        .onNodeWithTag(tag, useUnmergedTree = true)
        .fetchSemanticsNode()
        .size
        .height

    private fun bottomOf(tag: String): Float = compose
        .onNodeWithTag(tag, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
        .bottom

    private fun rootHeight(): Int = compose.onRoot().fetchSemanticsNode().size.height

    @Test
    fun `the hint bar keeps its full height on a short screen`() {
        setContent(KEYBOARD_UP)

        assertEquals(
            "the HintBar was measured shorter than the same bar on its own; " +
                "the screen's Column is handing the free height to the bar's " +
                "siblings instead of to them absorbing it",
            heightOf(REFERENCE_BAR),
            heightOf(SCREEN_BAR),
        )
    }

    @Test
    // The binding 200 dp width as well as the 200 dp height: the tightest
    // window the family supports.
    @Config(qualifiers = "w200dp-h960dp")
    fun `the hint bar is not squeezed out of existence`() {
        setContent(EXTREME_KEYBOARD_UP)

        assertTrue(
            "the HintBar measured ${heightOf(SCREEN_BAR)}px tall, so it is gone. " +
                "A Column measures its unweighted children in order, and nothing " +
                "in this one expands, so the bar is left with whatever the header " +
                "and the field did not use.",
            heightOf(SCREEN_BAR) > 0,
        )
    }

    @Test
    fun `the hint bar sits at the bottom of a full screen`() {
        setContent(FULL_SCREEN)

        val bottom = bottomOf(SCREEN_BAR)
        val root = rootHeight()
        assertTrue(
            "the HintBar ends at ${"%.0f".format(bottom)} of a root $root tall, " +
                "so it is floating under the save row rather than at the bottom. " +
                "The content above it needs to be the weighted child.",
            bottom >= root - 1f,
        )
    }

    private companion object {
        /** What the window is left with once the IME is up in landscape. */
        val KEYBOARD_UP = 240.dp
        /** The same on a small phone, which is the tight case. */
        val EXTREME_KEYBOARD_UP = 200.dp
        /** An untouched window, to show the bar belongs at the bottom of it. */
        val FULL_SCREEN = 960.dp

        const val SCREEN_BAR = "rename-hint-bar"
        const val REFERENCE_BAR = "reference-hint-bar"
    }
}
