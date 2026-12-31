package com.crowleysimon.launcher.testing.robots

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement

/** UI-only robot for the activity-hosted Rename screen (no ViewModel/fixture ownership). */
class RenameScreenRobot(private val composeRule: ComposeTestRule) {
    fun awaitOpen() {
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
    }

    fun assertOpen() {
        composeRule.onNodeWithText("Rename app").assertExists()
    }

    fun assertAbsent() {
        composeRule.onAllNodesWithText("Rename app").assertCountEquals(0)
    }

    fun awaitHeaderSubtitle(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText(label) and !hasSetTextAction(), 5_000)
    }

    fun awaitEraseHint() {
        composeRule.waitUntilExactlyOneExists(hasText("Erase"), 5_000)
    }

    fun replaceText(text: String) {
        composeRule.onNode(hasSetTextAction()).performTextReplacement(text)
    }

    fun clickSaveHint() {
        composeRule.onNodeWithTag("hint-OK").performClick()
    }

    fun saveWithIme() {
        composeRule.onNode(hasSetTextAction()).performImeAction()
    }

    fun assertFieldFocused() {
        composeRule.onNode(hasSetTextAction()).assertIsFocused()
    }

    fun assertFieldContains(text: String, substring: Boolean = false) {
        composeRule.onNode(hasSetTextAction()).assertTextContains(text, substring = substring)
    }
}
