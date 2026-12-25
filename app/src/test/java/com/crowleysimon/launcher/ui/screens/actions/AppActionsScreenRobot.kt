package com.crowleysimon.launcher.ui.screens.actions

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator

/** All Compose mechanics for the real AppActionsScreen; state stays owned by its test. */
class AppActionsScreenRobot(
    harness: ScreenTestHarness,
) : ScreenRobot<ScreenTestHarness>(harness) {
    fun setContent(
        navigator: Navigator,
        controller: AppController,
        viewModel: AppActionsViewModel,
        settled: (AppActionsUiState) -> Boolean,
    ) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    AppActionsScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        waitUntil(TIMEOUT) { settled(viewModel.state.value) }
        waitForIdle()
    }

    fun assertTextExists(text: String) {
        withCompose { onNodeWithText(text).assertExists() }
    }

    fun assertTextAbsent(text: String) {
        withCompose { onNodeWithText(text).assertDoesNotExist() }
    }

    /** The header renders "  <subtitle>"; nothing else on the screen repeats it. */
    fun assertSubtitleOnly(subtitle: String) {
        withCompose {
            onAllNodesWithText(subtitle, substring = true).assertCountEquals(1)
        }
    }

    fun clickText(text: String) {
        withCompose { onNodeWithText(text).performClick() }
    }

    fun assertTextFocused(text: String) {
        withCompose { onNodeWithText(text).assertIsFocused() }
    }

    fun awaitText(text: String) {
        withCompose {
            waitUntil(TIMEOUT) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    fun awaitTextAbsence(text: String) {
        withCompose {
            waitUntil(TIMEOUT) { onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
        }
    }

    fun pressCall(text: String) {
        withCompose { onNodeWithText(text).performKeyInput { pressKey(Key.Call) } }
    }

    fun pressDirectionRight(text: String) {
        withCompose { onNodeWithText(text).performKeyInput { pressKey(Key.DirectionRight) } }
    }

    fun pressDirectionCenter(text: String) {
        withCompose { onNodeWithText(text).performKeyInput { pressKey(Key.DirectionCenter) } }
    }

    fun awaitState(viewModel: AppActionsViewModel, condition: (AppActionsUiState) -> Boolean) {
        waitUntil(TIMEOUT) { condition(viewModel.state.value) }
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
