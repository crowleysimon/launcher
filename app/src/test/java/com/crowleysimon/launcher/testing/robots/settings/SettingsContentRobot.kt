package com.crowleysimon.launcher.testing.robots.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.screens.settings.SettingsContent
import com.crowleysimon.launcher.ui.screens.settings.SettingsUiState

/** Isolated SettingsContent fixtures, row presentation, and reset-hint interactions. */
class SettingsContentRobot : ScreenTestHarness() {
    fun render(state: SettingsUiState) {
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    SettingsContent(
                        state = state,
                        onActivate = {},
                        onCycleStyle = {},
                        onCycleDim = {},
                        onClose = {},
                    )
                }
            }
        }
    }

    fun renderFamilyOverride(
        state: SettingsUiState,
        onResetStyle: () -> Unit,
        controller: AppController? = null,
    ) {
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides com.crowleysimon.family.ui.components.FamilyHintBarStyle.DEFAULT) {
                    SettingsContent(
                        state = state,
                        onActivate = {},
                        onCycleStyle = {},
                        onCycleDim = {},
                        onClose = {},
                        onResetStyle = onResetStyle,
                        controller = controller,
                    )
                }
            }
        }
    }

    fun assertEveryRowKeepsOwnNumber() {
        assertTextExists("1 Default home")
        assertTextExists("2 Hidden apps")
        assertTextExists("3 Notification filter")
        assertTextExists("4 Notification log")
        assertTextExists("5 Hint bar")
        assertTextExists("6 Wallpaper dim")
    }

    fun assertRowsShowTheirValues() {
        assertTextExists("Yes")
        assertTextExists("2 hidden apps")
        assertTextExists("2 apps")
        assertTextExists("Compact")
        assertTextExists("20%")
    }

    fun assertUnheldHomeRoleShowsNotSet() {
        assertTextExists("Not set")
        assertTextAbsent("Set as default home")
    }

    fun assertFilterAccessNeeded() = assertTextExists("Access needed")

    fun assertAdjustHintGone() = assertTextAbsent("Adjust")

    /** Preserve the original four separate root-key actions and final idle boundary. */
    fun focusHintBarRow() {
        repeat(4) {
            withCompose {
                onRoot().performKeyInput { pressKey(Key.DirectionDown) }
            }
        }
        waitForIdle()
    }

    fun assertFollowFamilyHintShown() = assertTextExists("Follow family")

    fun clickFollowFamilyHint() = withCompose {
        onNodeWithText("Follow family").performClick()
    }

    private fun assertTextExists(text: String) = withCompose {
        onNodeWithText(text).assertExists()
    }

    private fun assertTextAbsent(text: String) = withCompose {
        onNodeWithText(text).assertDoesNotExist()
    }
}
