package com.crowleysimon.launcher.testing.robots.notifications

import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.launcher.testing.robots.ComposeRobot
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import org.robolectric.Shadows.shadowOf

internal const val NOTIFICATION_TIMEOUT = 5_000L

/** Exact text/semantics operations shared by notification robots, never by the test classes. */
abstract class NotificationRobot<I : ComposeRobot<*>>(
    driver: I,
) : ScreenRobot<I>(driver) {

    fun awaitText(
        text: String,
        substring: Boolean = false,
        timeoutMillis: Long = NOTIFICATION_TIMEOUT,
    ) = withCompose {
        waitUntilExactlyOneExists(hasText(text, substring = substring), timeoutMillis)
    }

    fun awaitAnyText(text: String, timeoutMillis: Long = NOTIFICATION_TIMEOUT) = withCompose {
        waitUntil(timeoutMillis) {
            onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun awaitTag(tag: String, timeoutMillis: Long = NOTIFICATION_TIMEOUT) = withCompose {
        waitUntilExactlyOneExists(hasTestTag(tag), timeoutMillis)
    }

    fun awaitTextGone(text: String, timeoutMillis: Long = NOTIFICATION_TIMEOUT) = withCompose {
        waitUntil(timeoutMillis) {
            onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }

    fun assertTextExists(
        text: String,
        substring: Boolean = false,
        useUnmergedTree: Boolean = false,
    ) = withCompose {
        onNodeWithText(text, substring = substring, useUnmergedTree = useUnmergedTree).assertExists()
    }

    fun assertTextAbsent(
        text: String,
        substring: Boolean = false,
        useUnmergedTree: Boolean = false,
    ) = withCompose {
        onNodeWithText(text, substring = substring, useUnmergedTree = useUnmergedTree)
            .assertDoesNotExist()
    }

    fun assertTextCount(text: String, expected: Int, substring: Boolean = false) = withCompose {
        onAllNodesWithText(text, substring = substring).assertCountEquals(expected)
    }

    fun assertTextCombinationExists(vararg texts: String) = withCompose {
        val matcher = texts.map { text -> hasText(text) }
            .reduce { combined, next -> combined and next }
        onNode(matcher).assertExists()
    }

    fun assertTextCombinationAbsent(vararg texts: String) = withCompose {
        val matcher = texts.map { text -> hasText(text) }
            .reduce { combined, next -> combined and next }
        onNode(matcher).assertDoesNotExist()
    }

    fun assertTextSelected(text: String) = withCompose {
        onNodeWithText(text).assertIsSelected()
    }

    fun awaitSelectedText(text: String, alsoContaining: String? = null) = withCompose {
        var matcher = hasText(text) and isSelected()
        if (alsoContaining != null) matcher = matcher and hasText(alsoContaining)
        waitUntilExactlyOneExists(matcher, NOTIFICATION_TIMEOUT)
    }

    fun clickText(text: String, substring: Boolean = false) = withCompose {
        onNodeWithText(text, substring = substring).performClick()
    }

    fun clickDialogButton(text: String) = withCompose {
        onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()
    }
}

/** Real MainActivity drives the original activity.dispatchKeyEvent path with the same idle boundary. */
class LauncherNotificationRobot(
    app: LauncherAppRobot,
) : NotificationRobot<LauncherAppRobot>(app) {

    fun pressHardwareKey(keyCode: Int): Boolean {
        val consumed = driver.dispatchHardware(keyCode)
        waitForIdle()
        return consumed
    }

    fun pressBack() {
        driver.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        waitForIdle()
    }

    fun sendHomeIntent() {
        runOnUiThread {
            driver.activity.onNewIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            )
        }
        waitForIdle()
    }

    fun openFilterScreenFromSettings() {
        pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("Notification access")
    }

    fun openNotificationFilterFromHome(firstAppLabel: String) {
        pressHardwareKey(KeyEvent.KEYCODE_STAR)
        awaitText("Default home", substring = true)
        pressHardwareKey(KeyEvent.KEYCODE_3)
        awaitText("Notification access")
        awaitText(firstAppLabel)
    }

    /** Preserve the service tests' four alternating main-looper and Compose idle turns. */
    fun idleMainLooperAndCompose() {
        repeat(4) {
            shadowOf(Looper.getMainLooper()).idle()
            waitForIdle()
        }
    }
}
