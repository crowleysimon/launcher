package com.crowleysimon.launcher.ui.screens.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class SettingsContentTest {
    @get:Rule val compose = createComposeRule()

    private fun setContent(state: SettingsUiState) {
        compose.setContent {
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

    @Test
    fun `every row keeps its own number`() {
        setContent(SettingsUiState())

        compose.onNodeWithText("1 Default home").assertExists()
        compose.onNodeWithText("2 Hidden apps").assertExists()
        compose.onNodeWithText("3 Notification filter").assertExists()
        compose.onNodeWithText("4 Notification log").assertExists()
        compose.onNodeWithText("5 Hint bar").assertExists()
        compose.onNodeWithText("6 Wallpaper dim").assertExists()
    }

    @Test
    fun `rows show their values`() {
        setContent(
            SettingsUiState(
                roleHeld = true,
                hiddenCount = 2,
                filteredCount = 2,
                notificationAccessGranted = true,
                hintBarStyle = HintBarStyle.COMPACT,
                wallpaperDim = 0.2f,
            ),
        )

        compose.onNodeWithText("Yes").assertExists()
        compose.onNodeWithText("2 hidden apps").assertExists()
        compose.onNodeWithText("2 apps").assertExists()
        compose.onNodeWithText("Compact").assertExists()
        compose.onNodeWithText("20%").assertExists()
    }

    @Test
    fun unheldHomeRoleShowsNotSet() {
        setContent(SettingsUiState(roleHeld = false))

        compose.onNodeWithText("Not set").assertExists()
        compose.onNodeWithText("Set as default home").assertDoesNotExist()
    }

    @Test
    fun `the filter row shows access needed without the grant`() {
        setContent(SettingsUiState(notificationAccessGranted = false, filteredCount = 3))

        compose.onNodeWithText("Access needed").assertExists()
    }

    @Test
    fun `the adjust hint is gone`() {
        setContent(SettingsUiState())

        compose.onNodeWithText("Adjust").assertDoesNotExist()
    }
}
