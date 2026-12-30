package com.crowleysimon.launcher.testing.robots

import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

class AppActionsScreenRobot(
    private val composeRule: ComposeTestRule,
    private val press: (Int) -> Boolean,
) {
    fun openFromAllApps() {
        press(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        press(KeyEvent.KEYCODE_STAR)
        awaitOpen()
    }

    fun awaitOpen() {
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)
    }

    fun awaitMenuHeader() {
        composeRule.waitUntilExactlyOneExists(hasText("App actions"), 5_000)
    }

    fun awaitAppSubtitle(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText("  $label"), 5_000)
    }

    fun awaitSubtitleContains(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText(label, substring = true), 5_000)
    }

    fun assertOpenActionAbsent() {
        composeRule.onAllNodesWithText("Assign to slot").assertCountEquals(0)
    }

    fun awaitRemoveFromSlot(slot: Int) {
        composeRule.waitUntilExactlyOneExists(
            hasText("Remove from slot $slot", substring = true),
            5_000,
        )
    }

    fun awaitNoRemoveFromSlot(slot: Int) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Remove from slot $slot", substring = true)
                .fetchSemanticsNodes().isEmpty()
        }
    }

    fun awaitAppRemovedMessage() {
        composeRule.waitUntilExactlyOneExists(hasText("This app is no longer installed."), 5_000)
    }

    fun awaitRenameAction() {
        composeRule.waitUntilExactlyOneExists(hasText("Rename", substring = true), 5_000)
    }

    fun awaitNumberedRenameRow(number: Int) {
        composeRule.waitUntilExactlyOneExists(hasText("$number Rename"), 5_000)
    }

    fun awaitResetNameAction() {
        composeRule.waitUntilExactlyOneExists(hasText("Reset name", substring = true), 5_000)
    }

    fun awaitResetNameGone() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Reset name", substring = true)
                .fetchSemanticsNodes().isEmpty()
        }
    }

    fun awaitHideAction(number: Int) {
        composeRule.waitUntilExactlyOneExists(hasText("$number Hide", substring = true), 5_000)
    }

    fun awaitFilterNotificationsAction() {
        composeRule.waitUntilExactlyOneExists(
            hasText("Filter notifications", substring = true),
            5_000,
        )
    }

    fun awaitAllowNotificationsAction() {
        composeRule.waitUntilExactlyOneExists(
            hasText("Allow notifications", substring = true),
            5_000,
        )
    }

    fun awaitFilterQueuedMessage() {
        composeRule.waitUntilExactlyOneExists(
            hasText("Filtering is queued until notification access is granted.", substring = true),
            5_000,
        )
    }

    fun assertUninstallActionAbsent() {
        composeRule.onAllNodesWithText("Uninstall", substring = true).assertCountEquals(0)
    }

    fun assertSingleUninstallAction() {
        composeRule.onAllNodes(hasText("Uninstall", substring = true)).assertCountEquals(1)
    }

    fun assertRowSelected(text: String) {
        composeRule.onNodeWithText(text, substring = true).assertIsSelected()
    }

    fun assertExactlyOneSelectedRow() {
        composeRule.onAllNodes(isSelected()).assertCountEquals(1)
    }

    fun awaitHideConfirm(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText("Hide?"), 5_000)
        composeRule.waitUntilExactlyOneExists(
            hasText(
                "$label will be removed from All apps. To bring it back, open Settings, then Hidden apps.",
            ),
            5_000,
        )
    }

    fun awaitHideConfirmGone() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Hide?").fetchSemanticsNodes().isEmpty()
        }
    }

    fun confirmHideDialog() {
        composeRule.onNode(hasText("Hide") and hasAnyAncestor(isDialog())).performClick()
    }

    fun awaitResetNameConfirm() {
        composeRule.waitUntilExactlyOneExists(hasText("Reset name?"), 5_000)
    }

    fun confirmResetNameDialog() {
        composeRule.onNode(hasText("Reset name") and hasAnyAncestor(isDialog())).performClick()
    }

    fun awaitUninstallConfirm(label: String? = null) {
        composeRule.waitUntilExactlyOneExists(hasText("Uninstall?"), 5_000)
        if (label != null) {
            composeRule.waitUntilExactlyOneExists(
                hasText("$label will be removed from this phone."),
                5_000,
            )
        }
    }

    fun assertUninstallConfirmAbsent() {
        composeRule.onAllNodesWithText("Uninstall?").assertCountEquals(0)
    }

    fun awaitUninstallConfirmGone() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Uninstall?").fetchSemanticsNodes().isEmpty()
        }
    }

    fun confirmUninstallDialog() {
        composeRule.onNode(hasText("Uninstall") and hasAnyAncestor(isDialog())).performClick()
    }

    fun clickCancel() {
        composeRule.onNodeWithText("Cancel").performClick()
    }
}
