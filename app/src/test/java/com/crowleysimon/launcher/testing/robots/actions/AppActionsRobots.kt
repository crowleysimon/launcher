package com.crowleysimon.launcher.testing.robots.actions

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot

/** Compose mechanics for activity-hosted app actions, with the original v2 activity factory. */
open class AppActionsRobot : LauncherAppRobot() {
    fun installApps(apps: List<AppEntry>) {
        setInstalledApps(apps)
        awaitTag("tile-0")
    }

    fun setInstalledApps(apps: List<AppEntry>) {
        TestDoubles.packageSource.entries = apps
        TestDoubles.packageSource.notifyChange()
    }

    fun press(keyCode: Int) {
        dispatchHardware(keyCode)
        waitForIdle()
    }

    fun openAllApps() {
        press(KeyEvent.KEYCODE_POUND)
        awaitText("Type digits to search")
    }

    /** `#`, then `*` on the focused row: the first app, Camera, unpinned. */
    fun openActions() {
        openAllApps()
        press(KeyEvent.KEYCODE_STAR)
        awaitText("Assign to slot", substring = true)
    }

    fun awaitText(text: String, substring: Boolean = false) = withCompose {
        waitUntilExactlyOneExists(hasText(text, substring = substring), 5_000)
    }

    fun awaitTag(tag: String) = withCompose {
        waitUntilExactlyOneExists(hasTestTag(tag), 5_000)
    }

    fun awaitNoText(text: String, substring: Boolean = false) = withCompose {
        waitUntil(5_000) { onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isEmpty() }
    }

    fun awaitAppLaunch() {
        waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
    }

    fun clickText(text: String, substring: Boolean = false) = withCompose {
        onNodeWithText(text, substring = substring).performClick()
    }

    fun clickDialogAction(text: String) = withCompose {
        onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()
    }

    fun assertTextExists(text: String, substring: Boolean = false) = withCompose {
        onNodeWithText(text, substring = substring).assertExists()
    }

    fun assertTextAbsent(text: String, substring: Boolean = false) = withCompose {
        onNodeWithText(text, substring = substring).assertDoesNotExist()
    }

    fun assertTextCount(text: String, count: Int, substring: Boolean = false) = withCompose {
        onAllNodesWithText(text, substring = substring).assertCountEquals(count)
    }

    fun assertAllTextCount(text: String, count: Int, substring: Boolean = false) = withCompose {
        onAllNodes(hasText(text, substring = substring)).assertCountEquals(count)
    }

    fun assertRowHasLabelAndBadge(label: String, badge: String) = withCompose {
        onAllNodes(hasText(label) and hasText(badge)).assertCountEquals(1)
    }

    fun replaceRenameText(text: String) = withCompose {
        onNode(hasSetTextAction()).performTextReplacement(text)
    }

    fun clickSaveHint() = withCompose { onNodeWithTag("hint-OK").performClick() }

    fun saveRenameWithIme() = withCompose { onNode(hasSetTextAction()).performImeAction() }

    fun assertRenameFieldFocused() = withCompose { onNode(hasSetTextAction()).assertIsFocused() }

    fun assertRenameFieldContains(text: String, substring: Boolean = false) = withCompose {
        onNode(hasSetTextAction()).assertTextContains(text, substring = substring)
    }

    fun sendPreImeDigitOne(): Boolean {
        val consumed = dispatchPreIme(KeyEvent.KEYCODE_1)
        waitForIdle()
        return consumed
    }

    /** Deliberately no added idle: the original gate probe returned its consumption immediately. */
    fun sendCallAtImeGate(): Boolean = dispatchHardware(KeyEvent.KEYCODE_CALL)

    /** One regular, not pre-IME, DOWN/UP event pair with the original shared timestamp. */
    fun sendCallDownAndUp(): Pair<Boolean, Boolean> {
        val consumed = runOnUiThread {
            val downTime = SystemClock.uptimeMillis()
            val down = KeyEvent(
                downTime,
                downTime,
                KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_CALL,
                0,
            )
            val up = KeyEvent(
                downTime,
                downTime,
                KeyEvent.ACTION_UP,
                KeyEvent.KEYCODE_CALL,
                0,
            )
            val downHandled = activity.dispatchKeyEvent(down)
            val upHandled = activity.dispatchKeyEvent(up)
            downHandled to upHandled
        }
        waitForIdle()
        return consumed
    }

    fun assertRowSelected(text: String, substring: Boolean = false) = withCompose {
        onNodeWithText(text, substring = substring).assertIsSelected()
    }

    fun assertExactlyOneSelectedRow() = withCompose { onAllNodes(isSelected()).assertCountEquals(1) }
}

class AppActionsFlowRobot : AppActionsRobot()

class AppMenuFlowRobot : AppActionsRobot() {
    /** `#`, the T9 digits of the label, then `*` for the focused app's menu. */
    fun openMenuFor(query: String, firstRow: String) {
        press(KeyEvent.KEYCODE_POUND)
        awaitText("Type digits to search")
        query.forEach { press(KeyEvent.KEYCODE_0 + it.digitToInt()) }
        awaitText(queryLabel(query))
        press(KeyEvent.KEYCODE_STAR)
        awaitText("App actions")
        awaitText(firstRow, substring = true)
    }

    private fun queryLabel(query: String): String = when (query) {
        CAMERA_QUERY -> "Camera"
        SETTINGS_QUERY -> "Settings"
        else -> error("no expectation for $query")
    }

    companion object {
        /** T9 of "Camera" and of "Settings" (S=7 E=3 T=8 T=8 I=4 N=6 G=4 S=7). */
        const val CAMERA_QUERY = "226372"
        const val SETTINGS_QUERY = "73884647"

        /** Avoids the real Settings package, which DefaultSeeds would pin before typing. */
        const val SYSTEM_PACKAGE = "com.example.syssettings"
    }
}
