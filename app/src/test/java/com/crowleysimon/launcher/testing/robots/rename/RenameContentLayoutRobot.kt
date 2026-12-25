package com.crowleysimon.launcher.testing.robots.rename

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.screens.rename.RenameContent
import com.crowleysimon.launcher.ui.screens.rename.RenameUiState

class RenameContentLayoutRobot : ScreenTestHarness() {
    private val hints = listOf(
        Hint("OK", "Save", onClick = null),
        Hint("Back", "Erase", onClick = null),
    )

    fun showKeyboardUpViewport() = showViewport(KEYBOARD_UP)

    fun showExtremeKeyboardUpViewport() = showViewport(EXTREME_KEYBOARD_UP)

    fun showFullViewport() = showViewport(FULL_SCREEN)

    /** Exactly the original constrained screen plus unconstrained reference bar. */
    private fun showViewport(height: Dp) {
        setContent {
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
        waitForIdle()
    }

    fun referenceBarHeight(): Int = heightOf(REFERENCE_BAR)

    fun screenBarHeight(): Int = heightOf(SCREEN_BAR)

    fun screenBarBottom(): Float = bottomOf(SCREEN_BAR)

    fun rootHeight(): Int = withCompose { onRoot().fetchSemanticsNode().size.height }

    private fun heightOf(tag: String): Int = withCompose {
        onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().size.height
    }

    private fun bottomOf(tag: String): Float = withCompose {
        onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.bottom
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
