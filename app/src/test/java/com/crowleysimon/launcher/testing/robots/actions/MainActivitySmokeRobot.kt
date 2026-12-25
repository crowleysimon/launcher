package com.crowleysimon.launcher.testing.robots.actions

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot

class MainActivitySmokeRobot : LauncherAppRobot() {
    fun assertHomeRendered() = withCompose {
        waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        onNodeWithText("All apps").assertExists()
    }

    fun windowFlags(): Int = activity.window.attributes.flags
}
