package com.crowleysimon.launcher.ui.screens.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntSize
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Compose mechanics for the real home screen and its isolated content. */
class HomeRobot : ScreenRobot<ScreenTestHarness>(ScreenTestHarness()), TestRule {
    override fun apply(base: Statement, description: Description): Statement = driver.apply(base, description)
    fun showScreen(
        navigator: Navigator,
        controller: AppController,
        viewModel: HomeViewModel,
        timeoutMillis: Long,
    ) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HomeScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        // The default seed pins slot 1 from the real catalogue.
        waitUntil(timeoutMillis) { viewModel.state.value.slots.firstOrNull()?.entry != null }
        waitForIdle()
    }

    fun showContent(
        state: HomeUiState,
        focusedIndex: Int = 0,
        onActivate: (Int) -> Unit = {},
        onOpenLog: () -> Unit = {},
    ) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HomeContent(
                        state = state,
                        focusedIndex = focusedIndex,
                        iconLoader = { null },
                        onFocusChange = {},
                        onActivate = onActivate,
                        onLongPress = {},
                        onOpenAllApps = {},
                        onOpenSettings = {},
                        onOpenDialer = {},
                        onOpenLog = onOpenLog,
                    )
                }
            }
        }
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

    fun assertTextCount(text: String, count: Int) {
        withCompose {
            onAllNodesWithText(text).assertCountEquals(count)
        }
    }

    fun waitForText(text: String, timeoutMillis: Long) {
        waitUntil(timeoutMillis) {
            withCompose { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    fun assertTileExists(index: Int) {
        withCompose { onNodeWithTag("tile-$index").assertExists() }
    }

    fun assertTileSelected(index: Int) {
        withCompose { onNodeWithTag("tile-$index").assertIsSelected() }
    }

    fun assertTileNotSelected(index: Int) {
        withCompose { onNodeWithTag("tile-$index").assertIsNotSelected() }
    }

    fun assertHintExists(key: String) {
        withCompose { onNodeWithTag("hint-$key", useUnmergedTree = true).assertExists() }
    }

    fun assertHintDoesNotExist(key: String) {
        withCompose { onNodeWithTag("hint-$key", useUnmergedTree = true).assertDoesNotExist() }
    }

    fun assertGlanceStatusDoesNotExist() {
        withCompose { onNodeWithTag("home-glance-status").assertDoesNotExist() }
    }

    fun assertGlanceStatusExists() {
        withCompose { onNodeWithTag("home-glance-status").assertExists() }
    }

    fun assertTileIconHeightAtLeast(index: Int, height: Dp) {
        withCompose {
            onNodeWithTag("tile-icon-$index", useUnmergedTree = true)
                .assertHeightIsAtLeast(height)
        }
    }

    fun tileAndIconSize(index: Int): Pair<IntSize, IntSize> = withCompose {
        val icon = onNodeWithTag("tile-icon-$index", useUnmergedTree = true)
            .fetchSemanticsNode().size
        val tile = onNodeWithTag("tile-$index").fetchSemanticsNode().size
        icon to tile
    }

    fun tileAndLabelBounds(index: Int): Pair<Rect, Rect> = withCompose {
        val icon = onNodeWithTag("tile-icon-$index", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val label = onNodeWithTag("tile-label-$index", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        icon to label
    }

    fun pixelWidth(value: Dp): Float = withCompose {
        with(density) { value.toPx() }
    }

    fun assertEmptyNotificationHintExists() {
        withCompose { onNode(hasText("0") and hasText("Notifications")).assertExists() }
    }

    fun clickEmptyNotificationHint() {
        withCompose { onNode(hasText("0") and hasText("Notifications")).performClick() }
    }

    fun tileIconWidth(index: Int): Int = withCompose {
        onNodeWithTag("tile-icon-$index", useUnmergedTree = true)
            .fetchSemanticsNode().size.width
    }

    fun unclippedTileBounds(index: Int): DpRect = withCompose {
        onNodeWithTag("tile-$index", useUnmergedTree = true).getUnclippedBoundsInRoot()
    }

    fun unclippedLabelBounds(index: Int): DpRect = withCompose {
        onNodeWithTag("tile-label-$index", useUnmergedTree = true).getUnclippedBoundsInRoot()
    }

    fun unclippedHintBarBounds(): DpRect = withCompose {
        onNodeWithTag("hint-bar").getUnclippedBoundsInRoot()
    }

    fun unclippedIconBounds(index: Int): DpRect = withCompose {
        onNodeWithTag("tile-icon-$index", useUnmergedTree = true).getUnclippedBoundsInRoot()
    }

    fun moveFocusRight(controller: AppController) {
        runOnIdle {
            controller.handleDpad(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, firstPress = true)
        }
        waitForIdle()
    }

    fun enterDigit(controller: AppController, digit: Int) {
        runOnIdle { controller.handleDigit(digit) }
    }
}
