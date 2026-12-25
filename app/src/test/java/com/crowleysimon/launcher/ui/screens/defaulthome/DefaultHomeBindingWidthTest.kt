package com.crowleysimon.launcher.ui.screens.defaulthome

import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.defaulthome.DefaultHomeScreenRobot
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import org.junit.Assert.assertEquals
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
    @get:Rule val compose = ScreenTestHarness()

    private val screen = DefaultHomeScreenRobot(compose)

    private val role = FakeHomeRole()
    private val launcher = FakeAppLauncher()

    private fun setContent() {
        val viewModel = DefaultHomeViewModel(role = role, launcher = launcher)
        val navigator = Navigator().apply { push(Screen.DefaultHome) }
        val controller = AppController(navigator)
        screen.show(viewModel, navigator, controller)
    }

    @Test
    fun fitsAt200x320() {
        setContent()

        screen.assertManualRouteInsideRootAt200x320()

        screen.assertTextSelected("Choose home app")

        screen.pressDown()
        screen.assertTextSelected("Not now")

        screen.pressUp()
        screen.assertTextSelected("Choose home app")

        screen.pressCenter()
        screen.waitForIdle()

        assertEquals(1, role.requestCount)
        assertEquals(FakeHomeRole.REQUEST_ACTION, launcher.launched.single().action)
    }
}
