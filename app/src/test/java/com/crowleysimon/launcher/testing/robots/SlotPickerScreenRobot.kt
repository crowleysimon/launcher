package com.crowleysimon.launcher.testing.robots

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

class SlotPickerScreenRobot(private val composeRule: ComposeTestRule) {
    fun awaitSlot(slot: Int) {
        composeRule.waitUntilExactlyOneExists(hasText("Slot $slot · Choose an app"), 5_000)
    }

    fun assertSlotPromptAbsent(slot: Int) {
        composeRule.onAllNodesWithText("Slot $slot · Choose an app").assertCountEquals(0)
    }

    fun assertNoOpenAction() {
        composeRule.onAllNodesWithText("Open").assertCountEquals(0)
    }

    fun awaitOption(text: String) {
        composeRule.waitUntilExactlyOneExists(hasText(text), 5_000)
    }

    fun awaitAppSubtitle(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText(label, substring = true), 5_000)
    }

    fun clickOption(text: String) {
        composeRule.onNodeWithText(text).performClick()
    }
}
