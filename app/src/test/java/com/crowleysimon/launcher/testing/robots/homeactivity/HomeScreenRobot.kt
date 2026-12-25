package com.crowleysimon.launcher.testing.robots.homeactivity

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot

class HomeScreenRobot(driver: LauncherAppRobot) : LauncherScreenRobot(driver) {
    fun awaitTile(index: Int = 0) = withCompose {
        waitUntilExactlyOneExists(hasTestTag("tile-$index"), 5_000)
    }

    fun assertTileExists(index: Int = 0) = withCompose {
        onNodeWithTag("tile-$index").assertExists()
    }

    fun assertTileSelected(index: Int) = withCompose {
        onNodeWithTag("tile-$index").assertIsSelected()
    }

    fun awaitUnassigned(slot: Int = 1) = withCompose {
        waitUntilExactlyOneExists(hasText("$slot. Assign"), 5_000)
    }

    fun awaitPinned(slot: Int, label: String) = withCompose {
        waitUntilExactlyOneExists(hasText("$slot. $label"), 5_000)
    }

    fun awaitAllAppsHint() = withCompose {
        waitUntilExactlyOneExists(hasText("All apps"), 5_000)
    }

    fun clickTile(index: Int) = withCompose {
        onNodeWithTag("tile-$index").performClick()
    }

    fun longPressTile(index: Int) = withCompose {
        onNodeWithTag("tile-$index").performTouchInput { longClick() }
    }

    fun assertSingleHint(text: String) = withCompose {
        onAllNodesWithText(text).assertCountEquals(1)
    }

    fun clickHint(text: String) = withCompose {
        onNodeWithText(text).performClick()
    }

    fun awaitLaunchFailure(label: String) = withCompose {
        waitUntilExactlyOneExists(hasText("Couldn't open $label"), 5_000)
    }

    fun assertLaunchFailureAbsent(label: String) = withCompose {
        onAllNodesWithText("Couldn't open $label").assertCountEquals(0)
    }

    fun awaitDialerFailure() = withCompose {
        waitUntilExactlyOneExists(hasText("Couldn't open the dialer"), 5_000)
    }

    fun assertScrimAbsent() = withCompose {
        onNodeWithTag("home-scrim").assertDoesNotExist()
    }
}
