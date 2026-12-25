package com.crowleysimon.launcher.testing.robots.storage

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

open class CatalogueFlowRobot : LauncherFlowRobot() {
    fun openAllApps() {
        press(KeyEvent.KEYCODE_POUND)
        awaitText("Type digits to search")
    }

    fun closeAllApps() {
        press(KeyEvent.KEYCODE_BACK)
    }

    /** Gives an unhandled broadcast the same twenty idle/sleep opportunities as before. */
    fun allowRefreshToArrive() {
        repeat(20) {
            waitForIdle()
            Thread.sleep(25)
        }
    }
}

class PackageBroadcastFlowRobot : CatalogueFlowRobot()

class CatalogueRefreshFlowRobot : CatalogueFlowRobot()

class CatalogueErrorRetryRobot(
    private val harness: com.crowleysimon.launcher.testing.robots.ScreenTestHarness,
) {
    fun showHome(onRetry: () -> Unit) {
        harness.setContent {
            com.crowleysimon.launcher.ui.theme.LauncherTheme {
                com.crowleysimon.launcher.ui.screens.home.HomeContent(
                    state = com.crowleysimon.launcher.ui.screens.home.HomeUiState(
                        catalogueStatus = com.crowleysimon.launcher.apps.CatalogueStatus.ErrorNoCache,
                    ),
                    focusedIndex = 0,
                    iconLoader = { null },
                    onFocusChange = {},
                    onActivate = {},
                    onLongPress = {},
                    onOpenAllApps = {},
                    onOpenSettings = {},
                    onOpenDialer = {},
                    onOpenLog = {},
                    onRetry = onRetry,
                )
            }
        }
    }

    fun showAllApps(onRetry: () -> Unit) {
        harness.setContent {
            com.crowleysimon.launcher.ui.theme.LauncherTheme {
                com.crowleysimon.launcher.ui.screens.allapps.AllAppsContent(
                    state = com.crowleysimon.launcher.ui.screens.allapps.AllAppsUiState(
                        catalogueStatus = com.crowleysimon.launcher.apps.CatalogueStatus.ErrorNoCache,
                    ),
                    iconLoader = { null },
                    onConfirm = {},
                    onErase = {},
                    onFocusChange = {},
                    onActions = {},
                    onRetry = onRetry,
                )
            }
        }
    }

    fun clickHomeRetry() {
        harness.withCompose {
            onNodeWithText("Retry catalogue").assertIsDisplayed().performClick()
        }
    }

    fun clickAllAppsRetry() {
        harness.withCompose {
            onNodeWithText("Apps unavailable", substring = true).assertIsDisplayed()
            onNodeWithText("Retry catalogue").assertIsDisplayed().performClick()
        }
    }

    fun <T> runOnIdle(action: () -> T): T = harness.runOnIdle(action)
}
