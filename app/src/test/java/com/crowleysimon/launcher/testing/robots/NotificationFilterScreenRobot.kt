package com.crowleysimon.launcher.testing.robots

import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText

class NotificationFilterScreenRobot(
    private val composeRule: ComposeTestRule,
    private val press: (Int) -> Boolean,
) {
    fun openFromSettings() {
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitOpen()
    }

    fun openFromHome(firstAppLabel: String) {
        press(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)
        press(KeyEvent.KEYCODE_3)
        awaitOpen()
        awaitApp(firstAppLabel)
    }

    fun awaitOpen() {
        composeRule.waitUntilExactlyOneExists(hasText("Notification access"), 5_000)
    }

    fun assertOpen() {
        composeRule.onNodeWithText("Notification access").assertExists()
    }

    fun assertAbsent() {
        composeRule.onAllNodesWithText("Notification access").assertCountEquals(0)
    }

    fun awaitAccessStatus(status: String) {
        composeRule.waitUntilExactlyOneExists(hasText(status), 5_000)
    }

    fun awaitSearchPrompt() {
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }

    fun awaitQuery(query: String) {
        composeRule.waitUntilExactlyOneExists(hasText(query), 5_000)
    }

    fun awaitEraseHint() {
        composeRule.waitUntilExactlyOneExists(hasText("Erase"), 5_000)
    }

    fun assertEraseHintAbsent() {
        composeRule.onAllNodesWithText("Erase").assertCountEquals(0)
    }

    fun awaitApp(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText(label), 5_000)
    }

    fun assertSingleApp(label: String) {
        composeRule.onAllNodesWithText(label).assertCountEquals(1)
    }

    fun assertAppAbsent(label: String) {
        composeRule.onAllNodesWithText(label).assertCountEquals(0)
    }

    fun assertRowSelected(label: String) {
        composeRule.onNodeWithText(label).assertIsSelected()
    }

    fun assertRowNotSelected(label: String) {
        composeRule.onNodeWithText(label).assertIsNotSelected()
    }

    fun awaitSelectedApp(label: String, filtered: Boolean = false) {
        val matcher = if (filtered) {
            hasText(label) and isSelected() and hasText("Filtered")
        } else {
            hasText(label) and isSelected()
        }
        composeRule.waitUntilExactlyOneExists(matcher, 5_000)
    }

    fun awaitAppFiltered(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText(label) and hasText("Filtered"), 5_000)
    }

    fun awaitNoFilteredRows() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Filtered").fetchSemanticsNodes().isEmpty()
        }
    }

    fun assertNoAllowedRows() {
        composeRule.onAllNodesWithText("Allowed").assertCountEquals(0)
    }

    fun awaitResultCount(count: Int) {
        val noun = if (count == 1) "app" else "apps"
        composeRule.onNodeWithText("$count $noun", substring = true).assertExists()
    }
}
