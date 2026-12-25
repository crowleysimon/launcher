package com.crowleysimon.launcher.ui.screens.defaulthome

import android.content.Context
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.defaulthome.DefaultHomeScreenRobot
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The real [DefaultHomeScreen]: the only thing it can get wrong is not showing
 * the prompt, or opening nothing at all when OK is pressed.
 */
@RunWith(RobolectricTestRunner::class)
class DefaultHomeScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = ScreenTestHarness()

    private val screen = DefaultHomeScreenRobot(compose)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val role = FakeHomeRole()
    private val launcher = FakeAppLauncher()
    private lateinit var viewModel: DefaultHomeViewModel
    private lateinit var navigator: Navigator
    private lateinit var controller: AppController

    private fun str(@StringRes id: Int, vararg formatArgs: Any): String =
        context.getString(id, *formatArgs)

    private fun setContent() {
        viewModel = DefaultHomeViewModel(role = role, launcher = launcher)
        navigator = Navigator().apply { push(Screen.DefaultHome) }
        controller = AppController(navigator)
        screen.show(viewModel, navigator, controller)
    }

    @Test
    fun `the prompt shows the title and body`() {
        setContent()

        screen.assertTextExists(str(R.string.default_home_title))
        screen.assertTextExists(str(R.string.default_home_body, str(R.string.app_name)))
    }

    @Test
    fun `the prompt names this app and offers the role choice`() {
        setContent()

        val appName = str(R.string.app_name)
        val body = str(R.string.default_home_body, appName)

        assertTrue(body.contains(appName))
        screen.assertTextExists(body)
        screen.assertTextExists("Choose home app")
    }

    @Test
    fun `the choose row opens the home role request`() {
        setContent()

        screen.clickText(str(R.string.default_home_choose))
        screen.waitForIdle()

        assertEquals(FakeHomeRole.REQUEST_ACTION, launcher.launched.single().action)
    }

    @Test
    fun `OK on the selected choose row opens the home role request`() {
        setContent()

        // The focused row list owns OK now, so this goes through Compose's
        // normal key path rather than a screen-wide D-pad handler.
        screen.pressCenter()
        screen.waitForIdle()

        assertEquals(1, role.requestCount)
        assertEquals(FakeHomeRole.REQUEST_ACTION, launcher.launched.single().action)
    }

    @Test
    fun `a phone with no home role falls back to the home settings screen`() {
        role.canRequest = false
        setContent()

        screen.clickText(str(R.string.default_home_choose))
        screen.waitForIdle()

        assertEquals(Settings.ACTION_HOME_SETTINGS, launcher.launched.single().action)
    }

    @Test
    fun `a phone that refuses every screen still ends at plain settings`() {
        role.canRequest = false
        launcher.failActions = setOf(Settings.ACTION_HOME_SETTINGS)
        setContent()

        screen.clickText(str(R.string.default_home_choose))
        screen.waitForIdle()

        assertEquals(Settings.ACTION_SETTINGS, launcher.launched.single().action)
    }

    @Test
    fun `not now goes back to where the prompt was pushed from`() {
        setContent()

        screen.clickText(str(R.string.default_home_not_now))
        screen.runOnIdle { assertEquals(Screen.Home, navigator.current) }
    }

    @Test
    fun `down moves the selection without requesting the role`() {
        setContent()

        screen.pressDown()

        screen.assertTextSelected("Not now")
        screen.runOnIdle {
            assertEquals(0, role.requestCount)
            assertEquals(emptyList<android.content.Intent>(), launcher.launched)
        }
    }
}
