package com.crowleysimon.launcher.testing.robots.storage

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot

/** Compose mechanics shared by the real-activity persistence and catalogue flows. */
open class LauncherFlowRobot : LauncherAppRobot() {
    fun awaitText(text: String, timeoutMillis: Long = 5_000, substring: Boolean = false) {
        withCompose {
            waitUntilExactlyOneExists(hasText(text, substring = substring), timeoutMillis)
        }
    }

    fun awaitTag(tag: String, timeoutMillis: Long = 5_000) {
        withCompose { waitUntilExactlyOneExists(hasTestTag(tag), timeoutMillis) }
    }

    fun assertTextCount(text: String, count: Int, substring: Boolean = false) {
        withCompose {
            onAllNodesWithText(text, substring = substring).assertCountEquals(count)
        }
    }

    fun assertTextAbsent(text: String, substring: Boolean = false) {
        assertTextCount(text, 0, substring)
    }

    fun awaitNoText(text: String, timeoutMillis: Long = 5_000, substring: Boolean = false) {
        withCompose {
            waitUntil(timeoutMillis) {
                onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isEmpty()
            }
        }
    }

    fun assertTagSelected(tag: String) {
        withCompose { onNodeWithTag(tag).assertIsSelected() }
    }

    /** Same activity dispatch and immediate idle boundary as the original tests. */
    fun press(keyCode: Int) {
        dispatchHardware(keyCode)
        waitForIdle()
    }
}
