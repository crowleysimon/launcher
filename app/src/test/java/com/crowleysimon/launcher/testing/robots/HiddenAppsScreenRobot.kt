package com.crowleysimon.launcher.testing.robots

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

class HiddenAppsScreenRobot(private val composeRule: ComposeTestRule) {
    fun awaitOpen() {
        composeRule.waitUntilExactlyOneExists(hasText("Hidden apps"), 5_000)
    }

    fun awaitCountSummary(count: Int) {
        val noun = if (count == 1) "app" else "apps"
        composeRule.waitUntilExactlyOneExists(
            hasText("$count hidden $noun", substring = true),
            5_000,
        )
    }

    fun awaitApp(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText(label), 5_000)
    }

    fun awaitSelectedApp(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText(label) and isSelected(), 10_000)
    }

    fun clickRow(label: String) {
        composeRule.onNodeWithText(label).performClick()
    }

    fun awaitNoHiddenApps() {
        composeRule.waitUntilExactlyOneExists(hasText("No hidden apps"), 5_000)
    }
}
