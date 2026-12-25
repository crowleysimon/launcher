package com.crowleysimon.launcher.testing.robots.homeactivity

import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot

class AllAppsScreenRobot(driver: LauncherAppRobot) : LauncherScreenRobot(driver) {
    fun open() {
        dispatch(KeyEvent.KEYCODE_POUND)
        awaitSearchPrompt()
    }

    fun awaitSearchPrompt() = withCompose {
        waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }

    fun assertSearchPromptAbsent() = withCompose {
        onAllNodesWithText("Type digits to search").assertCountEquals(0)
    }

    fun assertSearchPromptDoesNotExist() = withCompose {
        onNodeWithText("Type digits to search").assertDoesNotExist()
    }

    fun awaitQuery(query: String) = withCompose {
        waitUntilExactlyOneExists(hasText(query), 5_000)
    }

    fun assertQueryAbsent(query: String) = withCompose {
        onAllNodesWithText(query).assertCountEquals(0)
    }

    fun awaitApp(label: String) = withCompose {
        waitUntilExactlyOneExists(hasText(label), 5_000)
    }

    fun assertAppAbsent(label: String) = withCompose {
        onAllNodesWithText(label).assertCountEquals(0)
    }

    fun assertSingleApp(label: String) = withCompose {
        onAllNodesWithText(label).assertCountEquals(1)
    }

    fun awaitNoAppsMatch() = withCompose {
        waitUntilExactlyOneExists(hasText("No apps match"), 5_000)
    }

    fun assertClearSearchHintAbsent() = withCompose {
        onAllNodesWithText("Press Back to clear the search").assertCountEquals(0)
    }

    fun awaitEraseDigitHint() = withCompose {
        waitUntilExactlyOneExists(hasText("Press Back to erase a digit"), 5_000)
    }

    /** Exact original semantics: wait for any matching selected semantics node, not a weaker text check. */
    fun awaitSelectedRow(label: String) = withCompose {
        waitUntil(5_000) {
            onAllNodes(hasText(label) and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun awaitExactlyOneSelectedApp(label: String) = withCompose {
        waitUntilExactlyOneExists(hasText(label) and isSelected(), 5_000)
    }

    fun awaitResultCount(text: String) = withCompose {
        waitUntilExactlyOneExists(hasText(text, substring = true), 5_000)
    }

    fun clickRow(label: String) = withCompose {
        onNodeWithText(label).performClick()
    }
}
