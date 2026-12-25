package com.crowleysimon.launcher.testing.robots.defaulthome

import android.view.KeyEvent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.role.LauncherActivityRobot
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.screens.defaulthome.DefaultHomeScreen
import com.crowleysimon.launcher.ui.screens.defaulthome.DefaultHomeViewModel
import org.junit.Assert.assertTrue

/** The fake-role activity flow; the test still owns all fake fixtures and their direct assertions. */
class DefaultHomeFlowRobot(
    driver: LauncherAppRobot,
) : LauncherActivityRobot(driver) {
    fun awaitExplainer() = awaitText("Set as your home app")

    fun grantHomeRole() {
        runOnUiThread { TestDoubles.homeRole.setHeld(true) }
    }

    /** Dispatches the real key, then waits only for the original fake-launch predicate. */
    fun pressExplainerOkAndAwaitLaunch() {
        driver.dispatchHardware(KeyEvent.KEYCODE_DPAD_CENTER)
        waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
    }

    fun awaitExplainerActions() {
        awaitText("Choose home app")
        awaitText("Not now")
        awaitText("Settings › Home app")
    }
}

/** Owns the real DefaultHomeScreen composition and all of its Compose-node mechanics. */
class DefaultHomeScreenRobot(
    driver: ScreenTestHarness,
) : ScreenRobot<ScreenTestHarness>(driver) {
    fun show(
        viewModel: DefaultHomeViewModel,
        navigator: Navigator,
        controller: AppController,
    ) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    DefaultHomeScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        waitForIdle()
    }

    fun assertTextExists(text: String) {
        withCompose { onNodeWithText(text).assertExists() }
    }

    fun assertTextSelected(text: String) {
        withCompose { onNodeWithText(text).assertIsSelected() }
    }

    fun clickText(text: String) {
        withCompose { onNodeWithText(text).performClick() }
    }

    fun pressCenter() = pressRoot(Key.DirectionCenter)

    fun pressDown() = pressRoot(Key.DirectionDown)

    fun pressUp() = pressRoot(Key.DirectionUp)

    private fun pressRoot(key: Key) {
        withCompose { onRoot().performKeyInput { pressKey(key) } }
    }

    fun assertManualRouteInsideRootAt200x320() {
        val (root, manualRoute) = withCompose {
            onRoot().getUnclippedBoundsInRoot() to
                onNodeWithText("Settings › Home app").getUnclippedBoundsInRoot()
        }
        assertTrue(
            "the manual route $manualRoute must stay inside the root $root at 200 x 320 dp",
            manualRoute.left >= root.left &&
                manualRoute.top >= root.top &&
                manualRoute.right <= root.right &&
                manualRoute.bottom <= root.bottom,
        )
    }
}
