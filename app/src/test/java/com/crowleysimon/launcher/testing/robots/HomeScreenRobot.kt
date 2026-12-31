package com.crowleysimon.launcher.testing.robots

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput

class HomeScreenRobot(private val composeRule: ComposeTestRule) {
    fun awaitTile(index: Int = 0, timeoutMillis: Long = 5_000) {
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-$index"), timeoutMillis)
    }

    fun assertTileExists(index: Int = 0) {
        composeRule.onNodeWithTag("tile-$index").assertExists()
    }

    fun assertTileSelected(index: Int) {
        composeRule.onNodeWithTag("tile-$index").assertIsSelected()
    }

    fun awaitTileSelected(index: Int, timeoutMillis: Long = 10_000) {
        composeRule.waitUntilExactlyOneExists(
            hasTestTag("tile-$index") and isSelected(),
            timeoutMillis,
        )
    }

    fun assertTileNotSelected(index: Int) {
        composeRule.onNodeWithTag("tile-$index").assertIsNotSelected()
    }

    fun awaitUnassigned(slot: Int = 1) {
        composeRule.waitUntilExactlyOneExists(hasText("$slot. Assign"), 5_000)
    }

    fun assertAssignSlotCount(count: Int) {
        composeRule.onAllNodesWithText("Assign", substring = true).assertCountEquals(count)
    }

    fun awaitPinned(slot: Int, label: String) {
        composeRule.waitUntilExactlyOneExists(hasText("$slot. $label"), 5_000)
    }

    fun assertPinnedAbsent(slot: Int, label: String) {
        composeRule.onAllNodesWithText("$slot. $label").assertCountEquals(0)
    }

    fun awaitLabelGone(label: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText(label, substring = true))
                .fetchSemanticsNodes().isEmpty()
        }
    }

    fun awaitAllAppsHint() {
        composeRule.waitUntilExactlyOneExists(hasText("All apps"), 5_000)
    }

    fun awaitAllAppsHintHidden() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("All apps").fetchSemanticsNodes().isEmpty()
        }
    }

    fun assertMoreHintAbsent() {
        composeRule.onAllNodesWithText("More").assertCountEquals(0)
    }

    fun clickTile(index: Int) {
        composeRule.onNodeWithTag("tile-$index").performClick()
    }

    fun longPressTile(index: Int) {
        composeRule.onNodeWithTag("tile-$index").performTouchInput { longClick() }
    }

    fun assertSingleHint(text: String) {
        composeRule.onAllNodesWithText(text).assertCountEquals(1)
    }

    fun clickHint(text: String) {
        composeRule.onNodeWithText(text).performClick()
    }

    fun awaitLaunchFailure(label: String) {
        composeRule.waitUntilExactlyOneExists(hasText("Couldn't open $label"), 5_000)
    }

    fun assertLaunchFailureAbsent(label: String) {
        composeRule.onAllNodesWithText("Couldn't open $label").assertCountEquals(0)
    }

    fun awaitDialerFailure() {
        composeRule.waitUntilExactlyOneExists(hasText("Couldn't open the dialer"), 5_000)
    }

    fun assertScrimAbsent() {
        composeRule.onNodeWithTag("home-scrim").assertDoesNotExist()
    }

    fun awaitHomeMenu(appLabel: String) {
        composeRule.waitUntilExactlyOneExists(
            hasText("Actions for $appLabel", substring = true),
            5_000,
        )
        composeRule.waitUntilExactlyOneExists(
            hasText("Launcher settings", substring = true),
            5_000,
        )
    }

    fun awaitGlanceStatus() {
        composeRule.waitUntilExactlyOneExists(hasTestTag("home-glance-status"), 5_000)
    }

    fun awaitGlanceStatusAbsent() {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("home-glance-status").fetchSemanticsNodes().isEmpty()
        }
    }

    fun awaitGlanceText(text: String) {
        composeRule.waitUntilExactlyOneExists(hasText(text), 5_000)
    }

    fun awaitMonogram(letter: String) {
        composeRule.waitUntilExactlyOneExists(hasText(letter), 5_000)
    }

    fun awaitMonogramAbsent(letter: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText(letter)).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onAllNodesWithText(letter).assertCountEquals(0)
    }
}
