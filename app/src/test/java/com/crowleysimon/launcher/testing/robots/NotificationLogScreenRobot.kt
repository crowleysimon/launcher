package com.crowleysimon.launcher.testing.robots

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

class NotificationLogScreenRobot(private val composeRule: ComposeTestRule) {
    fun awaitBadge(count: Int) {
        composeRule.waitUntilExactlyOneExists(hasText("Filtered ($count)"), 5_000)
    }

    fun assertBadgeAbsent(count: Int) {
        composeRule.onNodeWithText("Filtered ($count)").assertDoesNotExist()
    }

    fun clickBadge(count: Int) {
        composeRule.onNodeWithText("Filtered ($count)").performClick()
    }

    fun awaitAccessPrompt() {
        composeRule.waitUntilExactlyOneExists(
            hasText("Grant notification access", substring = true),
            5_000,
        )
    }

    fun clickGrantHint() {
        composeRule.onNodeWithText("Grant").performClick()
    }

    fun awaitEntry(text: String) {
        composeRule.waitUntilExactlyOneExists(hasText(text), 5_000)
    }

    fun assertEntryAbsent(text: String) {
        composeRule.onAllNodesWithText(text).assertCountEquals(0)
    }

    fun assertMetadataPrefix(appLabel: String) {
        composeRule.onNodeWithText("$appLabel · ", substring = true).assertExists()
    }

    /** Returns the merged row's metadata string starting with `"<appLabel> · "`. */
    fun metadataOf(title: String, appLabel: String): String {
        val node = composeRule.onAllNodes(hasText(title)).fetchSemanticsNodes().single()
        val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        return texts.single { it.startsWith("$appLabel · ") }
    }

    fun assertBodySelected(body: String) {
        composeRule.onNodeWithText(body).assertIsSelected()
    }

    fun clickEntry(text: String) {
        composeRule.onNodeWithText(text).performClick()
    }

    fun clickClearHint() {
        composeRule.onNodeWithText("Clear").performClick()
    }

    fun awaitNoFilteredNotifications() {
        composeRule.waitUntilExactlyOneExists(hasText("No filtered notifications"), 5_000)
    }

    fun assertNoFilteredNotificationsAbsent() {
        composeRule.onAllNodesWithText("No filtered notifications").assertCountEquals(0)
    }

    fun awaitClearConfirm() {
        composeRule.waitUntilExactlyOneExists(hasText("Clear notifications?"), 5_000)
    }

    fun assertClearConfirmAbsent() {
        composeRule.onNodeWithText("Clear notifications?").assertDoesNotExist()
    }

    fun awaitClearConfirmGone() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Clear notifications?").fetchSemanticsNodes().isEmpty()
        }
    }

    fun clickCancel() {
        composeRule.onNodeWithText("Cancel").performClick()
    }

    fun confirmClearDialog() {
        composeRule.onNode(hasText("Clear") and hasAnyAncestor(isDialog())).performClick()
    }

    fun awaitOpenFailure(packageName: String) {
        composeRule.waitUntilExactlyOneExists(hasText("Couldn't open $packageName"), 5_000)
    }
}
