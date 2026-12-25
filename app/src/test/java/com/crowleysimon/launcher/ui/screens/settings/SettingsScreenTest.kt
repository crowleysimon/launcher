package com.crowleysimon.launcher.ui.screens.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.robots.settings.SettingsScreenRobot
import com.crowleysimon.launcher.testing.testSettingsStore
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
    @get:Rule val screen = SettingsScreenRobot()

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

    private fun setContent(expected: SettingsUiState = SettingsUiState()) {
        navigator = Navigator().apply { push(Screen.Settings) }
        screen.render(navigator, viewModel)
        screen.awaitInitialState(viewModel, expected)
    }

    @Test
    fun `the six rows are numbered and titled`() {
        setContent()

        screen.assertSixRowsAreNumberedAndTitled()
    }

    @Test
    fun `an unheld home role is offered, a held one is not`() {
        setContent()

        screen.assertUnheldHomeRoleIsOffered()

        role.setHeld(true)
        screen.awaitRoleHeld(viewModel)

        screen.assertHeldHomeRoleIsNotOffered()
    }

    @Test
    fun `the hidden count follows the store`() {
        setContent()
        screen.assertHiddenCount(0)

        write { settings.hide("com.a.maps"); settings.hide("com.a.mail") }
        screen.awaitHiddenCount(viewModel, 2)

        screen.assertHiddenCount(2)
        screen.assertHiddenCountAbsent(0)
    }

    @Test
    fun `the filter row says access needed until the grant arrives`() {
        setContent()

        screen.assertFilterAccessNeeded()

        access.setGranted(true)
        screen.awaitNotificationAccessGranted(viewModel)

        screen.assertFilterOffAfterGrant()
    }

    @Test
    fun `a filtered app count appears once access is granted`() {
        access.setGranted(true)
        write { settings.filter("com.a.maps") }
        setContent(expected = SettingsUiState(filteredCount = 1, notificationAccessGranted = true))

        // The filter row counts filtered apps, not hidden ones.
        screen.assertFilteredAppCount(1)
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

        screen.assertHintBarStyle(HintBarStyle.COMPACT)
        screen.assertWallpaperDimPercent(20)
        screen.assertWallpaperDimOffAbsent()
    }

    @Test
    fun `the hidden apps row opens the hidden list`() {
        setContent()

        screen.openHiddenApps()
        screen.awaitCurrentScreen(navigator, Screen.HiddenApps)

        assertEquals(Screen.HiddenApps, navigator.current)
    }

    @Test
    fun `the notification filter row opens the filter list`() {
        setContent()

        screen.openNotificationFilter()
        screen.awaitCurrentScreen(navigator, Screen.NotificationFilter)

        assertEquals(Screen.NotificationFilter, navigator.current)
    }

    @Test
    fun `the notification log row opens the log`() {
        setContent()

        screen.openNotificationLog()
        screen.awaitCurrentScreen(navigator, Screen.NotificationLog)

        assertEquals(Screen.NotificationLog, navigator.current)
    }

    @Test
    fun `the default home row asks for the role`() {
        setContent()

        screen.requestDefaultHomeRole()
        screen.awaitDefaultHomeRoleRequest(launcher)

        assertEquals(1, role.requestCount)
        assertEquals(FakeHomeRole.REQUEST_ACTION, launcher.launched.single().action)
    }

    @Test
    fun `left and right cycle the hint bar style through the store`() {
        setContent()
        // Down x4 lands on "5 Hint bar", the first row that cycles.
        screen.focusRows(4)

        screen.cycleFocusedRowRight()
        screen.awaitStoredHintBarStyle(settings, HintBarStyle.COMPACT)
        screen.assertHintBarStyle(HintBarStyle.COMPACT)

        screen.cycleFocusedRowRight()
        screen.awaitStoredHintBarStyle(settings, HintBarStyle.OFF)
        // The row reads the new style. Whether the bar is then hidden is the
        // activity's job (it provides LocalHintBarStyle), not this screen's, so
        // the bar is still here under the style this test provides.
        screen.assertHintBarStyle(HintBarStyle.OFF)
        assertEquals(HintBarStyle.OFF, runBlocking { settings.hintBarStyle.first() })
    }

    @Test
    fun `left and right cycle the wallpaper dim through the store`() {
        setContent()
        val before = runBlocking { settings.wallpaperDim.first() }
        // Down x5 lands on "6 Wallpaper dim".
        screen.focusRows(5)

        screen.cycleFocusedRowRight()
        screen.awaitWallpaperDimChanged(settings, before)

        val after = runBlocking { settings.wallpaperDim.first() }
        assertEquals(true, after > before)
        screen.assertWallpaperDimPercent((after * 100).toInt())
    }

    @Test
    fun `the change hint appears only on horizontal cycling rows`() {
        setContent()

        screen.assertChangeHintAbsent()
        screen.focusRows(4)
        screen.assertChangeHintShown()
        screen.focusRows(1)
        screen.assertChangeHintShown()
    }

    private fun write(block: suspend () -> Unit) = runBlocking { block() }
}
