package com.crowleysimon.launcher

import android.provider.Settings
import android.view.KeyEvent
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings and the screens it owns: the default-home role chain, hidden apps,
 * the notification filter and the notification log, plus the two rows whose
 * value is a left/right cycle.
 *
 * The settings screen is a numbered menu, so a digit reaches a row directly;
 * these drive it that way where a screen test would only click.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class SettingsFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val access = FakeNotificationAccess(initialGranted = false).also {
        TestDoubles.notificationAccess = it
    }

    private val pump = { launcher.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp("com.example.camera", "Camera"),
            testApp("com.example.launcher", "Launcher"),
        )
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `the default-home row asks the system for the role when it is not held`() {
        TestDoubles.homeRole.setHeld(false)

        launcher.settings.openToDefaultHome()
        launcher.settings.awaitDefaultHomeNotSet()
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.awaitAppLaunch()
        assertEquals(FakeHomeRole.REQUEST_ACTION, TestDoubles.appLauncher.launched.single().action)
        assertEquals(1, TestDoubles.homeRole.requestCount)
    }

    @Test
    fun `the default-home row falls back to home settings without a role dialog`() {
        // Both entry points share the activity launch and its fallback: a ROM
        // without the role dialog must still leave the user on a real screen,
        // not make the Settings row inert.
        TestDoubles.homeRole.setHeld(false)
        TestDoubles.homeRole.intent = null

        launcher.settings.openToDefaultHome()
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.awaitAppLaunch()
        assertEquals(Settings.ACTION_HOME_SETTINGS, TestDoubles.appLauncher.launched.single().action)
        assertEquals(1, TestDoubles.homeRole.requestCount)
    }

    @Test
    fun `the default-home row opens home settings while the role is held`() {
        launcher.settings.openToDefaultHome()
        launcher.settings.awaitDefaultHomeYes()
        launcher.settings.assertDefaultHomeNotSetAbsent()

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.awaitAppLaunch()
        assertEquals(Settings.ACTION_HOME_SETTINGS, TestDoubles.appLauncher.launched.single().action)
        assertEquals(0, TestDoubles.homeRole.requestCount)
        launcher.settings.awaitDefaultHomeYes()
    }

    @Test
    fun `a digit opens a settings row without moving there first`() {
        launcher.settings.openToDefaultHome()

        // Row 2 is Hidden apps; the menu runs the action immediately.
        launcher.press(KeyEvent.KEYCODE_2)

        launcher.hiddenApps.awaitOpen()
        launcher.hiddenApps.awaitCountSummary(0)
        launcher.hiddenApps.awaitNoHiddenApps()
    }

    @Test
    fun `the hint bar row cycles once and persists the choice`() {
        launcher.settings.openToDefaultHome()
        launcher.settings.focusRow(5)
        // Row 1's label also contains "Default", so wait for the *selected*
        // Hint bar row's value instead of a string that is already on screen.
        launcher.settings.awaitSelectedDefaultHintBar()

        launcher.press(KeyEvent.KEYCODE_DPAD_RIGHT)

        launcher.settings.awaitHintBarStyle("Compact")
        assertEquals(HintBarStyle.COMPACT, onStore(pump) { settings.hintBarStyle.first() })
    }

    @Test
    fun `the wallpaper dim row steps forward and wraps at the ends`() {
        launcher.settings.openToDefaultHome()
        launcher.settings.focusRow(6)
        launcher.settings.awaitWallpaperDimPercent(55)

        launcher.press(KeyEvent.KEYCODE_DPAD_RIGHT)
        launcher.settings.awaitWallpaperDimPercent(70)

        launcher.press(KeyEvent.KEYCODE_DPAD_LEFT)
        launcher.settings.awaitWallpaperDimPercent(55)

        // 0.55 -> 0.4 -> 0.2 -> 0.0 -> 0.85: the presets wrap rather than clamp.
        repeat(4) { launcher.press(KeyEvent.KEYCODE_DPAD_LEFT) }
        launcher.settings.awaitWallpaperDimPercent(85)
        assertEquals(0.85f, onStore(pump) { settings.wallpaperDim.first() })
    }

    @Test
    fun `the filter row toggles an app and back`() {
        access.setGranted(true)

        launcher.settings.openToDefaultHome()
        launcher.settings.focusRow(3)
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.notificationFilter.awaitAccessStatus("Granted")

        // Down to the first app, then toggle it on and straight back off. The
        // row node merges the label and the state, so this is Camera's row and
        // not the other app's.
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.notificationFilter.awaitAppFiltered("Camera")
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.filtered.first() })

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.notificationFilter.awaitNoFilteredRows()
        launcher.notificationFilter.awaitResultCount(2)
        assertEquals(emptySet<String>(), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `a log row launches its app and leaves the log`() {
        access.setGranted(true)
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", "com.example.camera", "Ada", "Lunch?", 1L),
            FilteredNotification("k2", "com.example.launcher", "Bo", "Standup?", 2L),
        )
        launcher.notificationLog.awaitBadge(2)

        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("Ada")

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.awaitAppLaunch()
        assertEquals(
            "com.example.camera",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
        // Opening removes the entry, so only the second notification is left.
        launcher.notificationLog.awaitEntry("Standup?")
        launcher.notificationLog.assertEntryAbsent("Ada")
    }

    @Test
    fun `icon shape setting cycles shapes and persists in settings store`() {
        launcher.settings.openToDefaultHome()
        launcher.settings.focusRow(7)
        launcher.settings.awaitIconShapeRow()
        launcher.press(KeyEvent.KEYCODE_DPAD_RIGHT)
        launcher.settings.awaitIconShapeValue("Circle")
    }
}
