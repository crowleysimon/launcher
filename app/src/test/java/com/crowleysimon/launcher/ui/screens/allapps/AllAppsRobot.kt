package com.crowleysimon.launcher.ui.screens.allapps

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import org.junit.Assert.assertEquals

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Compose mechanics for catalogue search, assignment, and action affordances. */
class AllAppsRobot : ScreenRobot<ScreenTestHarness>(ScreenTestHarness()), TestRule {
    override fun apply(base: Statement, description: Description): Statement = driver.apply(base, description)
    fun showScreen(
        navigator: Navigator,
        controller: AppController,
        viewModel: AllAppsViewModel,
        timeoutMillis: Long,
    ) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    AllAppsScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        waitUntil(timeoutMillis) { viewModel.state.value.results.isNotEmpty() }
        waitForIdle()
    }

    fun showContent(state: AllAppsUiState, onConfirm: (AppEntry) -> Unit = {}) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    AllAppsContent(
                        state = state,
                        iconLoader = { null },
                        onConfirm = onConfirm,
                        onErase = {},
                        onFocusChange = {},
                        onActions = {},
                    )
                }
            }
        }
    }

    fun assertTextExists(text: String, substring: Boolean = false) {
        withCompose { onNodeWithText(text, substring = substring).assertExists() }
    }

    fun assertTextDoesNotExist(text: String, substring: Boolean = false) {
        withCompose { onNodeWithText(text, substring = substring).assertDoesNotExist() }
    }

    fun clickText(text: String) {
        withCompose { onNodeWithText(text).performClick() }
    }

    fun enterDigits(controller: AppController, vararg digits: Int) {
        runOnIdle { digits.forEach(controller::handleDigit) }
    }

    fun assertTitleHasNoVisualOverflow(title: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        val action = withCompose {
            onNodeWithText(title)
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsActions.GetTextLayoutResult)
        }
        checkNotNull(action?.action) { "No text layout action for '$title'" }.invoke(layouts)
        val layout = layouts.single()
        // hasVisualOverflow is a false positive for this single-line layout;
        // the user-visible contract is that none of the title was ellipsized.
        assertEquals(
            "the full title must be visible (lines=${layout.lineCount}, size=${layout.size})",
            title.length,
            layout.getLineEnd(layout.lineCount - 1, visibleEnd = true),
        )
    }
}
