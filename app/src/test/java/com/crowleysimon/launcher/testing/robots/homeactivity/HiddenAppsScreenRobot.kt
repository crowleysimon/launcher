package com.crowleysimon.launcher.testing.robots.homeactivity

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot

class HiddenAppsScreenRobot(driver: LauncherAppRobot) : LauncherScreenRobot(driver) {
    fun awaitOpen() = withCompose {
        waitUntilExactlyOneExists(hasText("Hidden apps"), 5_000)
    }

    fun awaitSelectedApp(label: String) = withCompose {
        waitUntilExactlyOneExists(hasText(label) and isSelected(), 10_000)
    }

    fun clickRow(label: String) = withCompose {
        onNodeWithText(label).performClick()
    }

    fun awaitNoHiddenApps() = withCompose {
        waitUntilExactlyOneExists(hasText("No hidden apps"), 5_000)
    }
}
