package com.crowleysimon.launcher.testing.robots.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText

/** Live family HintBar preferences across Home and the real activity-hosted Settings screen. */
class FamilyPreferencesFlowRobot : LauncherSettingsRobot() {
    fun awaitAllAppsHintHidden() = withCompose {
        waitUntil(TIMEOUT) {
            onAllNodesWithText("All apps").fetchSemanticsNodes().isEmpty()
        }
    }

    fun assertMoreHintAbsent() = withCompose {
        onAllNodesWithText("More").assertCountEquals(0)
    }

    fun awaitFamilyHintBarStyle(value: String) = awaitText(value)

    fun assertFollowFamilyHintAbsent() = withCompose {
        onAllNodesWithText("Follow family").assertCountEquals(0)
    }

    fun awaitFollowFamilyHint() = awaitText("Follow family")

    fun awaitFollowFamilyHintGone() = withCompose {
        waitUntil(TIMEOUT) {
            onAllNodesWithText("Follow family").fetchSemanticsNodes().isEmpty()
        }
    }

    fun awaitHomeWithAllApps() {
        awaitHomeTile()
        awaitText("All apps")
    }

    protected companion object {
        const val TIMEOUT = 5_000L
    }
}
