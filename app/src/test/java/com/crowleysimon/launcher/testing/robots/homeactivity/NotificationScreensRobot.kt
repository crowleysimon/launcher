package com.crowleysimon.launcher.testing.robots.homeactivity

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot

class NotificationFilterScreenRobot(driver: LauncherAppRobot) : LauncherScreenRobot(driver) {
    fun awaitOpen() = withCompose {
        waitUntilExactlyOneExists(hasText("Notification access"), 5_000)
    }

    fun assertRowSelected(label: String) = withCompose {
        onNodeWithText(label).assertIsSelected()
    }

    fun assertRowNotSelected(label: String) = withCompose {
        onNodeWithText(label).assertIsNotSelected()
    }
}

class NotificationLogScreenRobot(driver: LauncherAppRobot) : LauncherScreenRobot(driver) {
    fun awaitBadge(count: Int) = withCompose {
        waitUntilExactlyOneExists(hasText("Filtered ($count)"), 5_000)
    }

    fun awaitSender(sender: String) = withCompose {
        waitUntilExactlyOneExists(hasText(sender), 5_000)
    }

    fun assertBodySelected(body: String) = withCompose {
        onNodeWithText(body).assertIsSelected()
    }

    fun clickSender(sender: String) = withCompose {
        onNodeWithText(sender).performClick()
    }

    fun awaitNoFilteredNotifications() = withCompose {
        waitUntilExactlyOneExists(hasText("No filtered notifications"), 5_000)
    }
}
