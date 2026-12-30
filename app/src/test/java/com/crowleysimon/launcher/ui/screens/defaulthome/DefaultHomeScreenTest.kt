package com.crowleysimon.launcher.ui.screens.defaulthome

import android.content.Context
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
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

/**
 * The real [DefaultHomeScreen]: the only thing it can get wrong is not showing
 * the prompt, or opening nothing at all when OK is pressed.
 */
@RunWith(RobolectricTestRunner::class)
class DefaultHomeScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = createComposeRule()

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
    fun `the prompt shows the title and body`() {
        setContent()

        compose.onNodeWithText(str(R.string.default_home_title)).assertExists()
        compose.onNodeWithText(
            str(R.string.default_home_body, str(R.string.app_name)),
        ).assertExists()
    }

    @Test
    fun `the prompt names this app and offers the role choice`() {
        setContent()

        val appName = str(R.string.app_name)
        val body = str(R.string.default_home_body, appName)

        assertTrue(body.contains(appName))
        compose.onNodeWithText(body).assertExists()
        compose.onNodeWithText("Choose home app").assertExists()
    }

    @Test
    fun `the choose row opens the home role request`() {
        setContent()

        compose.onNodeWithText(str(R.string.default_home_choose)).performClick()
        compose.waitForIdle()

        assertEquals(FakeHomeRole.REQUEST_ACTION, launcher.launched.single().action)
    }

    @Test
    fun `OK on the selected choose row opens the home role request`() {
        setContent()

        // The focused row list owns OK now, so this goes through Compose's
        // normal key path rather than a screen-wide D-pad handler.
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()

        assertEquals(1, role.requestCount)
        assertEquals(FakeHomeRole.REQUEST_ACTION, launcher.launched.single().action)
    }

    @Test
    fun `a phone with no home role falls back to the home settings screen`() {
        role.canRequest = false
        setContent()

        compose.onNodeWithText(str(R.string.default_home_choose)).performClick()
        compose.waitForIdle()

        assertEquals(Settings.ACTION_HOME_SETTINGS, launcher.launched.single().action)
    }

    @Test
    fun `a phone that refuses every screen still ends at plain settings`() {
        role.canRequest = false
        launcher.failActions = setOf(Settings.ACTION_HOME_SETTINGS)
        setContent()

        compose.onNodeWithText(str(R.string.default_home_choose)).performClick()
        compose.waitForIdle()

        assertEquals(Settings.ACTION_SETTINGS, launcher.launched.single().action)
    }

    @Test
    fun `not now goes back to where the prompt was pushed from`() {
        setContent()

        compose.onNodeWithText(str(R.string.default_home_not_now)).performClick()
        compose.runOnIdle { assertEquals(Screen.Home, navigator.current) }
    }

    @Test
    fun `down moves the selection without requesting the role`() {
        setContent()

        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }

        compose.onNodeWithText("Not now").assertIsSelected()
        compose.runOnIdle {
            assertEquals(0, role.requestCount)
            assertEquals(emptyList<android.content.Intent>(), launcher.launched)
        }
    }
}
