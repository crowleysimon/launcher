package com.crowleysimon.launcher.testing.robots

import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import com.crowleysimon.launcher.testing.TestDoubles
import org.robolectric.Shadows.shadowOf

/** Compose and ContentObserver mechanics for the real-provider glance flows. */
class GlanceStatusFlowRobot : LauncherAppRobot() {
    val pump = { composeRule.waitForIdle() }

    fun dispatch(keyCode: Int) {
        dispatchHardware(keyCode)
        composeRule.waitForIdle()
    }

    fun awaitText(text: String, substring: Boolean = false) =
        composeRule.waitUntilExactlyOneExists(hasText(text, substring = substring), 5_000)

    fun awaitTag(tag: String) = composeRule.waitUntilExactlyOneExists(hasTestTag(tag), 5_000)

    fun awaitNoTag(tag: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
        }
    }

    fun awaitLaunchCount(count: Int) {
        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.size == count }
    }

    fun pressBack() {
        composeRule.activityRule.scenario.onActivity {
            it.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }

    fun notifyStatusChange(uri: Uri) {
        composeRule.runOnUiThread {
            composeRule.activity.contentResolver.notifyChange(uri, null)
            shadowOf(Looper.getMainLooper()).idle()
        }
        composeRule.waitForIdle()
    }
}
