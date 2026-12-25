package com.crowleysimon.launcher.testing.robots.homeactivity

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot

class AppActionsScreenRobot(driver: LauncherAppRobot) : LauncherScreenRobot(driver) {
    fun awaitOpen() = withCompose {
        waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)
    }

    fun assertOpenActionAbsent() = withCompose {
        onAllNodesWithText("Assign to slot").assertCountEquals(0)
    }

    fun awaitRemoveFromSlot(slot: Int) = withCompose {
        waitUntilExactlyOneExists(hasText("Remove from slot $slot", substring = true), 5_000)
    }

    fun assertRowSelected(text: String) = withCompose {
        onNodeWithText(text, substring = true).assertIsSelected()
    }
}

class SlotPickerScreenRobot(driver: LauncherAppRobot) : LauncherScreenRobot(driver) {
    fun awaitSlot(slot: Int) = withCompose {
        waitUntilExactlyOneExists(hasText("Slot $slot · Choose an app"), 5_000)
    }

    fun assertSlotPromptAbsent(slot: Int) = withCompose {
        onAllNodesWithText("Slot $slot · Choose an app").assertCountEquals(0)
    }

    fun assertNoOpenAction() = withCompose {
        onAllNodesWithText("Open").assertCountEquals(0)
    }

    fun awaitOption(text: String) = withCompose {
        waitUntilExactlyOneExists(hasText(text), 5_000)
    }

    fun clickOption(text: String) = withCompose {
        onNodeWithText(text).performClick()
    }
}
