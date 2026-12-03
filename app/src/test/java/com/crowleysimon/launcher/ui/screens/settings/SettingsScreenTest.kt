package com.crowleysimon.launcher.ui.screens.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The real [SettingsScreen]. The content composable already has a test for the
 * static row list; this covers the values the live stores produce and the two
 * rows that navigate.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h960dp")
class SettingsScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val role = FakeHomeRole(initialHeld = false)
    private val launcher = FakeAppLauncher()
    private val access = FakeNotificationAccess()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: SettingsViewModel
    private lateinit var navigator: Navigator

    @Before
    fun setUp() {
        settings = testSettingsStore(context, scope)
        viewModel = SettingsViewModel(
            role = role,
            settings = settings,
            access = access,
            launcher = launcher,
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun setContent(expected: SettingsUiState = SettingsUiState()) {
        navigator = Navigator().apply { push(Screen.Settings) }
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    SettingsScreen(navigator = navigator, viewModel = viewModel)
                }
            }
        }
        // Four stores feed the state; wait until the one under test has landed.
        compose.waitUntil(TIMEOUT) { viewModel.state.value == expected }
        compose.waitForIdle()
    }

    @Test
    fun `the six rows are numbered and titled`() {
        setContent()

        compose.onNodeWithText(str(R.string.title_settings)).assertExists()
        compose.onNodeWithText("1 ${str(R.string.settings_default_home)}").assertExists()
        compose.onNodeWithText("2 ${str(R.string.settings_hidden_apps)}").assertExists()
        compose.onNodeWithText("3 ${str(R.string.settings_notification_filter)}").assertExists()
        compose.onNodeWithText("4 Notification log").assertExists()
        compose.onNodeWithText("5 ${str(R.string.settings_hint_bar)}").assertExists()
        compose.onNodeWithText("6 ${str(R.string.settings_wallpaper_dim)}").assertExists()
    }

    @Test
    fun `an unheld home role is offered, a held one is not`() {
        setContent()

        compose.onNodeWithText(str(R.string.settings_default_home_no)).assertExists()
        compose.onNodeWithText(str(R.string.settings_default_home_yes)).assertDoesNotExist()

        role.setHeld(true)
        compose.waitUntil(TIMEOUT) { viewModel.state.value.roleHeld }
        compose.waitForIdle()

        compose.onNodeWithText(str(R.string.settings_default_home_yes)).assertExists()
        compose.onNodeWithText(str(R.string.settings_default_home_no)).assertDoesNotExist()
    }

    @Test
    fun `the hidden count follows the store`() {
        setContent()
        compose.onNodeWithText(count(0)).assertExists()

        write { settings.hide("com.a.maps"); settings.hide("com.a.mail") }
        compose.waitUntil(TIMEOUT) { viewModel.state.value.hiddenCount == 2 }
        compose.waitForIdle()

        compose.onNodeWithText(count(2)).assertExists()
        compose.onNodeWithText(count(0)).assertDoesNotExist()
    }

    @Test
    fun `the filter row says access needed until the grant arrives`() {
        setContent()

        compose.onNodeWithText(str(R.string.filter_access_needed_settings)).assertExists()
        compose.onNodeWithText(str(R.string.filter_off)).assertDoesNotExist()

        access.setGranted(true)
        compose.waitUntil(TIMEOUT) { viewModel.state.value.notificationAccessGranted }
        compose.waitForIdle()

        compose.onNodeWithText(str(R.string.filter_off)).assertExists()
        compose.onNodeWithText(str(R.string.filter_access_needed_settings)).assertDoesNotExist()
    }

    @Test
    fun `a filtered app count appears once access is granted`() {
        access.setGranted(true)
        write { settings.filter("com.a.maps") }
        setContent(expected = SettingsUiState(filteredCount = 1, notificationAccessGranted = true))

        // The filter row counts filtered apps, not hidden ones.
        compose.onNodeWithText(
            context.resources.getQuantityString(R.plurals.filtered_apps_count, 1, 1),
        ).assertExists()
    }

    @Test
    fun `the hint bar and dim read their stored values`() {
        write {
            settings.setHintBarStyle(HintBarStyle.COMPACT)
            settings.setWallpaperDim(0.2f)
        }
        setContent(
            expected = SettingsUiState(hintBarStyle = HintBarStyle.COMPACT, wallpaperDim = 0.2f),
        )

        compose.onNodeWithText(str(R.string.hint_style_compact)).assertExists()
        compose.onNodeWithText(str(R.string.dim_percent, 20)).assertExists()
        compose.onNodeWithText(str(R.string.dim_off)).assertDoesNotExist()
    }

    @Test
    fun `the hidden apps row opens the hidden list`() {
        setContent()

        compose.onNodeWithText("2 ${str(R.string.settings_hidden_apps)}").performClick()
        compose.waitUntil(TIMEOUT) { navigator.current == Screen.HiddenApps }
        compose.waitForIdle()

        assertEquals(Screen.HiddenApps, navigator.current)
    }

    @Test
    fun `the notification filter row opens the filter list`() {
        setContent()

        compose.onNodeWithText("3 ${str(R.string.settings_notification_filter)}").performClick()
        compose.waitUntil(TIMEOUT) { navigator.current == Screen.NotificationFilter }
        compose.waitForIdle()

        assertEquals(Screen.NotificationFilter, navigator.current)
    }

    @Test
    fun `the notification log row opens the log`() {
        setContent()

        compose.onNodeWithText("4 Notification log").performClick()
        compose.waitUntil(TIMEOUT) { navigator.current == Screen.NotificationLog }
        compose.waitForIdle()

        assertEquals(Screen.NotificationLog, navigator.current)
    }

    @Test
    fun `the default home row asks for the role`() {
        setContent()

        compose.onNodeWithText("1 ${str(R.string.settings_default_home)}").performClick()
        compose.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(1, role.requestCount)
        assertEquals(FakeHomeRole.REQUEST_ACTION, launcher.launched.single().action)
    }

    @Test
    fun `left and right cycle the hint bar style through the store`() {
        setContent()
        // Down x4 lands on "5 Hint bar", the first row that cycles.
        focusRow(4)

        press(Key.DirectionRight)
        compose.waitUntil(TIMEOUT) {
            runBlocking { settings.hintBarStyle.first() } == HintBarStyle.COMPACT
        }
        compose.waitForIdle()
        compose.onNodeWithText(str(R.string.hint_style_compact)).assertExists()

        press(Key.DirectionRight)
        compose.waitUntil(TIMEOUT) {
            runBlocking { settings.hintBarStyle.first() } == HintBarStyle.OFF
        }
        compose.waitForIdle()
        // The row reads the new style. Whether the bar is then hidden is the
        // activity's job (it provides LocalHintBarStyle), not this screen's, so
        // the bar is still here under the style this test provides.
        compose.onNodeWithText(str(R.string.hint_style_off)).assertExists()
        assertEquals(HintBarStyle.OFF, runBlocking { settings.hintBarStyle.first() })
    }

    @Test
    fun `left and right cycle the wallpaper dim through the store`() {
        setContent()
        val before = runBlocking { settings.wallpaperDim.first() }
        // Down x5 lands on "6 Wallpaper dim".
        focusRow(5)

        press(Key.DirectionRight)
        compose.waitUntil(TIMEOUT) { runBlocking { settings.wallpaperDim.first() } != before }
        compose.waitForIdle()

        val after = runBlocking { settings.wallpaperDim.first() }
        assertEquals(true, after > before)
        compose.onNodeWithText(
            str(R.string.dim_percent, (after * 100).toInt()),
        ).assertExists()
    }

    @Test
    fun `the change hint appears only on horizontal cycling rows`() {
        setContent()

        compose.onNodeWithText(str(R.string.hint_change)).assertDoesNotExist()
        focusRow(4)
        compose.onNodeWithText(str(R.string.hint_change)).assertExists()
        focusRow(1)
        compose.onNodeWithText(str(R.string.hint_change)).assertExists()
    }

    /** The list opens on row 1; Left/Right only act on the two cycling rows. */
    private fun focusRow(times: Int) {
        repeat(times) { press(Key.DirectionDown) }
    }

    /** The list owns the D-pad, so the key has to go to the focusable root. */
    private fun press(direction: Key) = compose.onRoot().performKeyInput { pressKey(direction) }

    private fun count(value: Int) =
        context.resources.getQuantityString(R.plurals.hidden_apps_count, value, value)

    private fun write(block: suspend () -> Unit) = runBlocking { block() }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
