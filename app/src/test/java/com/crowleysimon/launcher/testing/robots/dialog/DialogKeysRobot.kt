package com.crowleysimon.launcher.testing.robots.dialog

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.launcher.MainActivity
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.robots.ComposeRobot

/**
 * The one legacy activity host required for dialog-window key delivery.
 * The v2 rule cannot route these semantics key events into the dialog window.
 */
@Suppress("DEPRECATION")
class DialogKeysRobot : ComposeRobot<AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>>(
    createAndroidComposeRule<MainActivity>(),
) {
    fun setUpCatalogue() {
        TestDoubles.packageSource.entries = listOf(
            AppEntry(
                packageName = CAMERA,
                activityName = "$CAMERA.Main",
                label = "Camera",
                versionCode = 1L,
                isSystem = false,
                launchIntent = Intent().setClassName(CAMERA, "$CAMERA.Main"),
            ),
        )
        TestDoubles.packageSource.notifyChange()
        awaitText("1. Assign")
    }

    private fun awaitText(text: String, substring: Boolean = false) = withCompose {
        waitUntilExactlyOneExists(hasText(text, substring = substring), 5_000)
    }

    private fun pressHardware(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        waitForIdle()
    }

    /** `#`, `*`, then row 6 (Uninstall) and the confirm is up. */
    fun openUninstallDialog() {
        pressHardware(KeyEvent.KEYCODE_POUND)
        awaitText("Type digits to search")
        pressHardware(KeyEvent.KEYCODE_STAR)
        awaitText("Assign to slot", substring = true)
        pressHardware(KeyEvent.KEYCODE_6)
        awaitText("Uninstall?")
    }

    fun assertCancelFocused() = withCompose { onNodeWithText("Cancel").assertIsFocused() }

    fun pressRightOnCancel() = withCompose {
        onNodeWithText("Cancel").performKeyInput { pressKey(Key.DirectionRight) }
    }

    fun pressLeftOnConfirm() = withCompose {
        confirmButton().performKeyInput { pressKey(Key.DirectionLeft) }
    }

    fun assertConfirmFocused() = withCompose { confirmButton().assertIsFocused() }

    fun pressCenterOnConfirm() = withCompose {
        confirmButton().performKeyInput { pressKey(Key.DirectionCenter) }
    }

    fun pressCenterOnCancel() = withCompose {
        onNodeWithText("Cancel").performKeyInput { pressKey(Key.DirectionCenter) }
    }

    fun awaitUninstallDismissed() = withCompose {
        waitUntil(5_000) { onAllNodes(hasText("Uninstall?")).fetchSemanticsNodes().isEmpty() }
    }

    fun assertAppActionsVisible() = withCompose { onNodeWithText("App actions").assertExists() }

    fun pressCallOnCancel() = withCompose {
        onNodeWithText("Cancel").performKeyInput { pressKey(Key.Call) }
        waitForIdle()
    }

    fun assertUninstallDisplayed() = withCompose { onNodeWithText("Uninstall?").assertIsDisplayed() }

    fun openClearLogDialog(notification: FilteredNotification) {
        TestDoubles.notificationLog.seed(notification)
        awaitText("Filtered (1)")
        pressHardware(KeyEvent.KEYCODE_0)
        awaitText("Ada")
        pressHardware(KeyEvent.KEYCODE_STAR)
        awaitText("Clear notifications?")
    }

    fun assertClearFocused() = withCompose { clearButton().assertIsFocused() }

    fun pressCenterOnClear() = withCompose {
        clearButton().performKeyInput { pressKey(Key.DirectionCenter) }
    }

    fun assertLogCleared() {
        awaitText("No filtered notifications")
    }

    private fun confirmButton() = composeRule.onNode(
        hasText("Uninstall") and hasAnyAncestor(isDialog()),
    )

    private fun clearButton() = composeRule.onNode(
        hasText("Clear") and hasAnyAncestor(isDialog()),
    )

    companion object {
        const val CAMERA = "com.example.camera"
    }
}
