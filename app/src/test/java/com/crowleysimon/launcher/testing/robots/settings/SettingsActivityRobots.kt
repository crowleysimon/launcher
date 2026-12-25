package com.crowleysimon.launcher.testing.robots.settings

import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.heldKeyEvents
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot

/** Real MainActivity settings navigation and hardware delivery shared by settings/family flows. */
open class LauncherSettingsRobot : LauncherAppRobot() {
    fun awaitHomeTile() = withCompose {
        waitUntilExactlyOneExists(hasTestTag("tile-0"), TIMEOUT)
    }

    fun openSettings() {
        dispatch(KeyEvent.KEYCODE_STAR)
        awaitText("Default home", substring = true)
    }

    /** Settings rows are 1-based on screen; preserve one hardware event per move. */
    fun focusSettingsRow(screenRow: Int) {
        repeat(screenRow - 1) { dispatch(KeyEvent.KEYCODE_DPAD_DOWN) }
    }

    fun activateFocusedRow() = dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

    fun cycleFocusedRowRight() = dispatch(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun cycleFocusedRowLeft() = dispatch(KeyEvent.KEYCODE_DPAD_LEFT)

    fun moveFocusDown() = dispatch(KeyEvent.KEYCODE_DPAD_DOWN)

    fun moveFocusUp() = dispatch(KeyEvent.KEYCODE_DPAD_UP)

    fun pressStar() = dispatch(KeyEvent.KEYCODE_STAR)

    fun holdStar(repeats: Int = 3) {
        for (event in heldKeyEvents(KeyEvent.KEYCODE_STAR, repeats = repeats)) {
            runOnUiThread { activity.dispatchKeyEvent(event) }
            waitForIdle()
        }
    }

    fun pressBack() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }

    fun awaitAppLaunch() {
        waitUntil(TIMEOUT) { TestDoubles.appLauncher.launched.isNotEmpty() }
    }

    protected fun dispatch(keyCode: Int) {
        dispatchHardware(keyCode)
        waitForIdle()
    }

    protected fun awaitText(text: String, substring: Boolean = false) = withCompose {
        waitUntilExactlyOneExists(hasText(text, substring = substring), TIMEOUT)
    }

    protected fun assertTextAbsentFromAllNodes(text: String) = withCompose {
        onAllNodesWithText(text).assertCountEquals(0)
    }

    protected companion object {
        const val TIMEOUT = 5_000L
    }
}

/** Numbered settings rows, cycling values, notification filter, and notification log. */
class SettingsFlowRobot : LauncherSettingsRobot() {
    fun awaitDefaultHomeNotSet() = awaitText("Not set", substring = true)

    fun awaitDefaultHomeYes() = awaitText("Yes")

    fun assertDefaultHomeNotSetAbsent() = assertTextAbsentFromAllNodes("Not set")

    fun openHiddenAppsWithDigit() = dispatch(KeyEvent.KEYCODE_2)

    fun awaitHiddenAppsOverview() {
        awaitText("Hidden apps")
        awaitText("0 hidden apps", substring = true)
        awaitText("No hidden apps")
    }

    /** Row 1 also contains Default, so retain the selected Hint bar row matcher. */
    fun awaitSelectedDefaultHintBar() = withCompose {
        waitUntil(TIMEOUT) {
            onAllNodes(hasText("Default", substring = true) and isSelected())
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun awaitCompactHintBar() = awaitText("Compact", substring = true)

    fun awaitWallpaperDimPercent(percent: Int) = awaitText("$percent%", substring = true)

    fun awaitNotificationAccessGranted() {
        awaitText("Notification access")
        awaitText("Granted")
    }

    fun awaitCameraFiltered() = withCompose {
        waitUntilExactlyOneExists(hasText("Camera") and hasText("Filtered"), TIMEOUT)
    }

    fun awaitNoFilteredAppRows() = withCompose {
        waitUntil(TIMEOUT) {
            onAllNodesWithText("Filtered").fetchSemanticsNodes().isEmpty()
        }
    }

    fun awaitTwoFilteredAppsSummary() = awaitText("2 apps", substring = true)

    fun awaitTwoFilteredNotifications() = awaitText("Filtered (2)")

    fun openNotificationLogWithDigit() = dispatch(KeyEvent.KEYCODE_0)

    fun awaitAdaNotification() = awaitText("Ada")

    fun awaitStandupWithoutAda() {
        awaitText("Standup?")
        assertTextAbsentFromAllNodes("Ada")
    }

    fun awaitIconShapeRow() = awaitText("Icon shape", substring = true)

    fun awaitCircleIconShape() = awaitText("Circle", substring = true)

    protected companion object {
        const val TIMEOUT = 5_000L
    }
}
