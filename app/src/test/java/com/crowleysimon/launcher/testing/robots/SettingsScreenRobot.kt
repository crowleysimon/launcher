package com.crowleysimon.launcher.testing.robots

import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

class SettingsScreenRobot(
    private val composeRule: ComposeTestRule,
    private val press: (Int) -> Boolean,
) {
    /** Opens Settings and waits for the screen header. */
    fun open() {
        press(KeyEvent.KEYCODE_STAR)
        awaitHeader()
    }

    /** Opens Settings and waits for the destination-unique Default home row. */
    fun openToDefaultHome() {
        press(KeyEvent.KEYCODE_STAR)
        awaitDefaultHome()
    }

    /** Opens Settings via the Home menu (`*`, Down, OK) when a home tile is populated. */
    fun openFromHomeMenu() {
        press(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(
            hasText("Launcher settings", substring = true),
            5_000,
        )
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitDefaultHome()
    }

    /** Settings rows are 1-based on screen; dispatches one Down key per move. */
    fun focusRow(screenRow: Int) {
        repeat(screenRow - 1) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
    }

    fun awaitHeader() {
        composeRule.waitUntilExactlyOneExists(hasText("Settings"), 5_000)
    }

    fun awaitDefaultHome() {
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)
    }

    fun assertDefaultHomeAbsent() {
        composeRule.onAllNodes(hasText("Default home", substring = true)).assertCountEquals(0)
    }

    fun awaitDefaultHomeNotSet() {
        composeRule.waitUntilExactlyOneExists(hasText("Not set", substring = true), 5_000)
    }

    fun awaitDefaultHomeYes() {
        composeRule.waitUntilExactlyOneExists(hasText("Yes"), 5_000)
    }

    fun assertDefaultHomeNotSetAbsent() {
        composeRule.onAllNodesWithText("Not set").assertCountEquals(0)
    }

    fun awaitRow(text: String, substring: Boolean = false) {
        composeRule.waitUntilExactlyOneExists(hasText(text, substring = substring), 5_000)
    }

    fun assertRowSelected(text: String) {
        composeRule.onNodeWithText(text, substring = true).assertIsSelected()
    }

    fun awaitRowSelected(text: String) {
        composeRule.waitUntilExactlyOneExists(
            hasText(text, substring = true) and isSelected(),
            5_000,
        )
    }

    fun clickRow(text: String) {
        composeRule.onNodeWithText(text).performClick()
    }

    fun awaitChangeHint() {
        composeRule.waitUntilExactlyOneExists(hasText("Change"), 5_000)
    }

    fun clickChangeHint() {
        composeRule.onNodeWithText("Change").performClick()
    }

    fun awaitNoChangeActions() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Change").fetchSemanticsNodes().isEmpty()
        }
    }

    fun awaitHiddenAppsSummary(count: Int) {
        val noun = if (count == 1) "app" else "apps"
        composeRule.waitUntilExactlyOneExists(
            hasText("$count hidden $noun", substring = true),
            5_000,
        )
    }

    fun awaitNotificationFilterSummary(text: String) {
        composeRule.waitUntilExactlyOneExists(hasText(text), 5_000)
    }

    fun awaitNotificationLogSummary(count: Int) {
        val noun = if (count == 1) "notification" else "notifications"
        composeRule.waitUntilExactlyOneExists(hasText("$count $noun"), 5_000)
    }

    /** Row 1 also contains "Default", so wait specifically on the selected Hint bar row. */
    fun awaitSelectedDefaultHintBar() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Default", substring = true) and isSelected())
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun awaitHintBarStyle(text: String, substring: Boolean = true) {
        composeRule.waitUntilExactlyOneExists(hasText(text, substring = substring), 5_000)
    }

    fun awaitFollowFamilyHint() {
        composeRule.waitUntilExactlyOneExists(hasText("Follow family"), 5_000)
    }

    fun assertFollowFamilyHintAbsent() {
        composeRule.onAllNodesWithText("Follow family").assertCountEquals(0)
    }

    fun awaitFollowFamilyHintGone() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Follow family").fetchSemanticsNodes().isEmpty()
        }
    }

    fun awaitWallpaperDimPercent(percent: Int) {
        composeRule.waitUntilExactlyOneExists(hasText("$percent%", substring = true), 5_000)
    }

    fun awaitIconShapeRow() {
        composeRule.waitUntilExactlyOneExists(hasText("Icon shape", substring = true), 5_000)
    }

    fun awaitIconShapeValue(shape: String) {
        composeRule.waitUntilExactlyOneExists(hasText(shape, substring = true), 5_000)
    }
}
