package com.crowleysimon.launcher.testing.robots

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

class DefaultHomeScreenRobot(private val composeRule: ComposeTestRule) {
    fun awaitExplainer() {
        composeRule.waitUntilExactlyOneExists(hasText("Set as your home app"), 5_000)
    }

    fun awaitExplainerActions() {
        composeRule.waitUntilExactlyOneExists(hasText("Choose home app"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Not now"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Settings › Home app"), 5_000)
    }

    fun clickNotNow() {
        composeRule.onNodeWithText("Not now").performClick()
    }

    fun assertExplainerHintsHidden() {
        composeRule.onNodeWithText("Later").assertDoesNotExist()
        composeRule.onNodeWithText("Choose").assertDoesNotExist()
    }
}
