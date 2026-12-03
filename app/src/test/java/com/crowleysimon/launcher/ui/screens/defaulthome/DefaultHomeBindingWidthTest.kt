package com.crowleysimon.launcher.ui.screens.defaulthome

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The default-home explainer at the family's binding 200 x 320 dp.
 *
 * The old paragraph could not fit its manual Settings route above the two-row
 * hint bar at this width. This drives the replacement rows: the route must stay
 * on screen, Choose must own focus first, Down must reach Not now, and OK on
 * Choose must still request the home role.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w200dp-h320dp")
class DefaultHomeBindingWidthTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = createComposeRule()

    private val role = FakeHomeRole()
    private val launcher = FakeAppLauncher()

    private fun setContent() {
        val viewModel = DefaultHomeViewModel(role = role, launcher = launcher)
        val navigator = Navigator().apply { push(Screen.DefaultHome) }
        val controller = AppController(navigator)
        compose.setContent {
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
        compose.waitForIdle()
    }

    @Test
    fun fitsAt200x320() {
        setContent()

        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val manualRoute = compose.onNodeWithText("Settings › Home app")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "the manual route $manualRoute must stay inside the root $root at 200 x 320 dp",
            manualRoute.left >= root.left &&
                manualRoute.top >= root.top &&
                manualRoute.right <= root.right &&
                manualRoute.bottom <= root.bottom,
        )

        compose.onNodeWithText("Choose home app").assertIsSelected()

        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithText("Not now").assertIsSelected()

        compose.onRoot().performKeyInput { pressKey(Key.DirectionUp) }
        compose.onNodeWithText("Choose home app").assertIsSelected()

        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()

        assertEquals(1, role.requestCount)
        assertEquals(FakeHomeRole.REQUEST_ACTION, launcher.launched.single().action)
    }
}
