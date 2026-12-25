package com.crowleysimon.launcher.testing.robots

import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.heldKeyEvents

/** UI mechanics for the real-activity keypad integration flows. */
class KeypadFlowRobot : LauncherAppRobot() {
    /** Keeps the Robolectric looper turning while the store is read. */
    val pump = { composeRule.waitForIdle() }

    fun dispatch(keyCode: Int, repeatCount: Int = 0) {
        dispatchHardware(keyCode, repeatCount)
        composeRule.waitForIdle()
    }

    fun hold(keyCode: Int, repeats: Int = 3) {
        for (event in heldKeyEvents(keyCode, repeats)) {
            composeRule.runOnUiThread { composeRule.activity.dispatchKeyEvent(event) }
            composeRule.waitForIdle()
        }
    }

    /** [keyCode] through the real dispatch: did the app consume the press? */
    fun keyConsumed(keyCode: Int, repeatCount: Int = 0): Boolean {
        val consumed = dispatchHardware(keyCode, repeatCount)
        composeRule.waitForIdle()
        return consumed
    }

    fun awaitLaunch() = composeRule.waitUntil(5_000) {
        TestDoubles.appLauncher.launched.isNotEmpty()
    }

    fun awaitTag(tag: String, timeoutMillis: Long = 5_000) =
        composeRule.waitUntilExactlyOneExists(hasTestTag(tag), timeoutMillis)

    fun awaitText(text: String, substring: Boolean = false, timeoutMillis: Long = 5_000) =
        composeRule.waitUntilExactlyOneExists(hasText(text, substring = substring), timeoutMillis)

    fun awaitSelectedTag(tag: String, timeoutMillis: Long = 10_000) =
        composeRule.waitUntilExactlyOneExists(hasTestTag(tag) and isSelected(), timeoutMillis)

    fun assertSelected(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsSelected()
    }

    fun assertNotSelected(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsNotSelected()
    }

    fun assertTextCount(text: String, count: Int) {
        composeRule.onAllNodesWithText(text).assertCountEquals(count)
    }

    fun awaitSelectedText(text: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText(text) and isSelected())
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun assertSelectedTextCount(text: String, count: Int) {
        composeRule.onAllNodes(hasText(text) and isSelected()).assertCountEquals(count)
    }

    fun openAllApps() {
        dispatch(KeyEvent.KEYCODE_POUND)
        awaitText("Type digits to search")
    }

    fun openSettings() {
        dispatch(KeyEvent.KEYCODE_STAR)
        awaitText("Launcher settings", substring = true)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("Default home", substring = true)
    }

    val lifecycleState: Lifecycle.State get() = composeRule.activity.lifecycle.currentState
    val isFinishing: Boolean get() = composeRule.activity.isFinishing
}
