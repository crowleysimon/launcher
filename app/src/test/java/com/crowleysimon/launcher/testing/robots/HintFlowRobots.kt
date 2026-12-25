package com.crowleysimon.launcher.testing.robots

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue

/** Hint-bar navigation, clicks, and geometry on the real launcher activity. */
class HintBarPinnedFlowRobot : LauncherAppRobot() {
    fun dispatch(keyCode: Int) {
        dispatchHardware(keyCode)
        composeRule.waitForIdle()
    }

    fun awaitText(text: String, substring: Boolean = false) =
        composeRule.waitUntilExactlyOneExists(hasText(text, substring = substring), 5_000)

    /** The last hint's bottom sits within a bar's padding of the root bottom. */
    fun assertPinned(lastHintLabel: String) {
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val hint = composeRule.onNodeWithText(lastHintLabel).getUnclippedBoundsInRoot()
        val gap = (root.bottom - hint.bottom).value
        assertTrue(
            "'$lastHintLabel' ends ${"%.0f".format(gap)}dp above the root bottom " +
                "(${root.bottom}); the screen root is not handing it the window bottom",
            gap < 16f,
        )
    }
}

/** Hint-bar tap actions and their corresponding keypad navigation. */
class HintTapFlowRobot : LauncherAppRobot() {
    val pump = { composeRule.waitForIdle() }

    fun dispatch(keyCode: Int) {
        dispatchHardware(keyCode)
        composeRule.waitForIdle()
    }

    fun awaitText(text: String, substring: Boolean = false) =
        composeRule.waitUntilExactlyOneExists(hasText(text, substring = substring), 5_000)

    fun clickText(text: String) {
        composeRule.onNodeWithText(text).performClick()
    }

    fun openAllApps() {
        dispatch(android.view.KeyEvent.KEYCODE_POUND)
        awaitText("Type digits to search")
    }

    /** `#`, then `*` on the focused row: Camera, unpinned. */
    fun openActions() {
        openAllApps()
        dispatch(android.view.KeyEvent.KEYCODE_STAR)
        awaitText("Assign to slot", substring = true)
    }
}
