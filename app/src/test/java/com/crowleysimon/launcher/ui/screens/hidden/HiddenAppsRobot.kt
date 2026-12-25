package com.crowleysimon.launcher.ui.screens.hidden

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.DpRect
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.nav.Navigator

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Compose mechanics for hidden rows, shrinking lists, and their real view model. */
class HiddenAppsRobot : ScreenRobot<ScreenTestHarness>(ScreenTestHarness()), TestRule {
    override fun apply(base: Statement, description: Description): Statement = driver.apply(base, description)
    private var clampApps by mutableStateOf(emptyList<AppEntry>())

    fun showScreen(
        navigator: Navigator,
        viewModel: HiddenAppsViewModel,
        source: FakePackageSource,
        timeoutMillis: Long,
    ) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HiddenAppsScreen(navigator = navigator, viewModel = viewModel)
                }
            }
        }
        // The catalogue has to be in before "empty" means anything.
        waitUntil(timeoutMillis) { source.entries.isNotEmpty() }
        waitForIdle()
    }

    fun showIdentityScreen(navigator: Navigator, viewModel: HiddenAppsViewModel) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HiddenAppsScreen(navigator, viewModel)
                }
            }
        }
    }

    fun showContent(state: HiddenAppsUiState, onUnhide: (AppEntry) -> Unit = {}) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HiddenAppsContent(
                        state = state,
                        iconLoader = { null },
                        onUnhide = onUnhide,
                        onClose = {},
                    )
                }
            }
        }
    }

    fun showUnhidingLastAppContent(initialApps: List<AppEntry>) {
        var apps by mutableStateOf(initialApps)
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HiddenAppsContent(
                        state = HiddenAppsUiState(apps = apps),
                        iconLoader = { null },
                        onUnhide = { apps = emptyList() },
                        onClose = {},
                    )
                }
            }
        }
    }

    fun showSelectionClampContent(initialApps: List<AppEntry>) {
        clampApps = initialApps
        driver.setContent {
            MaterialTheme {
                HiddenAppsContent(
                    state = HiddenAppsUiState(apps = clampApps),
                    iconLoader = { null },
                    onUnhide = {},
                    onClose = {},
                )
            }
        }
    }

    fun shrinkSelectionTo(apps: List<AppEntry>) {
        runOnIdle { clampApps = apps }
    }

    fun assertTextExists(text: String) {
        withCompose { onNodeWithText(text).assertExists() }
    }

    fun assertTextDoesNotExist(text: String) {
        withCompose { onNodeWithText(text).assertDoesNotExist() }
    }

    fun clickText(text: String) {
        withCompose { onNodeWithText(text).performClick() }
    }

    fun waitForText(text: String, timeoutMillis: Long) {
        waitUntil(timeoutMillis) {
            withCompose { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    fun assertTextSelected(text: String) {
        withCompose { onNodeWithText(text).assertIsSelected() }
    }

    fun emptyMessageBounds(): DpRect = withCompose {
        onNodeWithText("No hidden apps").getUnclippedBoundsInRoot()
    }

    fun pressDownOnRoot() {
        withCompose { onRoot().performKeyInput { pressKey(Key.DirectionDown) } }
    }
}
