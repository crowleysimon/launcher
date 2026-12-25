package com.crowleysimon.launcher.testing.robots.homeactivity

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot

class SettingsScreenRobot(driver: LauncherAppRobot) : LauncherScreenRobot(driver) {
    /** Uses the same header wait as the focus-memory and touch flows. */
    fun open() {
        dispatch(KeyEvent.KEYCODE_STAR)
        awaitHeader()
    }

    /** Uses the destination-unique Default home wait used by the home and recreation flows. */
    fun openToDefaultHome() {
        dispatch(KeyEvent.KEYCODE_STAR)
        awaitDefaultHome()
    }

    fun awaitHeader() = withCompose {
        waitUntilExactlyOneExists(hasText("Settings"), 5_000)
    }

    fun awaitDefaultHome() = withCompose {
        waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)
    }

    fun awaitRow(text: String, substring: Boolean = false) = withCompose {
        waitUntilExactlyOneExists(hasText(text, substring = substring), 5_000)
    }

    fun assertRowSelected(text: String) = withCompose {
        onNodeWithText(text, substring = true).assertIsSelected()
    }

    fun awaitRowSelected(text: String) = withCompose {
        waitUntilExactlyOneExists(hasText(text, substring = true) and isSelected(), 5_000)
    }

    fun clickRow(text: String) = withCompose {
        onNodeWithText(text).performClick()
    }

    fun awaitNoChangeActions() = withCompose {
        waitUntil(5_000) {
            onAllNodesWithText("Change").fetchSemanticsNodes().isEmpty()
        }
    }
}
