package com.crowleysimon.launcher.testing.robots

import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

class AllAppsScreenRobot(
    private val composeRule: ComposeTestRule,
    private val press: (Int) -> Boolean,
) {
    fun open() {
        press(KeyEvent.KEYCODE_POUND)
        awaitSearchPrompt()
    }

    fun awaitSearchPrompt() {
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }

    fun assertSearchPromptAbsent() {
        composeRule.onAllNodesWithText("Type digits to search").assertCountEquals(0)
    }

    fun awaitQuery(query: String) {
        composeRule.waitUntilExactlyOneExists(hasText(query), 5_000)
    }

    fun assertQueryAbsent(query: String) {
        composeRule.onAllNodesWithText(query).assertCountEquals(0)
    }

    fun awaitApp(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText(label), 5_000)
    }

    fun assertAppAbsent(label: String) {
        composeRule.onAllNodesWithText(label).assertCountEquals(0)
    }

    fun assertSingleApp(label: String) {
        composeRule.onAllNodesWithText(label).assertCountEquals(1)
    }

    fun awaitNoAppsMatch() {
        composeRule.waitUntilExactlyOneExists(hasText("No apps match"), 5_000)
    }

    fun assertClearSearchHintAbsent() {
        composeRule.onAllNodesWithText("Press Back to clear the search").assertCountEquals(0)
    }

    fun awaitEraseDigitHint() {
        composeRule.waitUntilExactlyOneExists(hasText("Press Back to erase a digit"), 5_000)
    }

    /** Waits for any matching selected semantics node. */
    fun awaitSelectedRow(label: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText(label) and isSelected())
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun awaitExactlyOneSelectedApp(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText(label) and isSelected(), 5_000)
    }

    fun assertNoSelectedApp(label: String) {
        composeRule.onAllNodes(hasText(label) and isSelected()).assertCountEquals(0)
    }

    fun awaitResultCount(text: String) {
        composeRule.waitUntilExactlyOneExists(hasText(text, substring = true), 5_000)
    }

    fun assertRowHasLabelAndBadge(label: String, badge: String) {
        composeRule.onAllNodes(hasText(label) and hasText(badge)).assertCountEquals(1)
    }

    fun awaitHeader() {
        composeRule.waitUntilExactlyOneExists(hasText("All apps"), 5_000)
    }

    fun awaitLaunchFailure(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText("Couldn't open $label"), 5_000)
    }

    fun clickRow(label: String) {
        composeRule.onNodeWithText(label).performClick()
    }

    fun clickActionsHint() {
        composeRule.onNodeWithText("Actions").performClick()
    }
}
