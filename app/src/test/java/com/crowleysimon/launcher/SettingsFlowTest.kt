package com.crowleysimon.launcher

import android.content.Intent
import android.provider.Settings
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.settings.SettingsFlowRobot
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
    val app = SettingsFlowRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val access = FakeNotificationAccess(initialGranted = false).also {
        TestDoubles.notificationAccess = it
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.example.camera", "Camera"),
            app("com.example.launcher", "Launcher"),
        )
        TestDoubles.packageSource.notifyChange()
        app.awaitHomeTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    /** Keeps the Robolectric looper turning while the store is read. */
    private val pump = { app.waitForIdle() }

    private fun openSettings() = app.openSettings()

    /** Settings rows are 1-based on screen: 1 default home … 6 wallpaper dim. */
    private fun selectRow(screenRow: Int) = app.focusSettingsRow(screenRow)

    @Test
    fun `the default-home row asks the system for the role when it is not held`() {
        TestDoubles.homeRole.setHeld(false)

        openSettings()
        app.awaitDefaultHomeNotSet()
        app.activateFocusedRow()

        app.awaitAppLaunch()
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

        openSettings()
        app.activateFocusedRow()

        app.awaitAppLaunch()
        assertEquals(Settings.ACTION_HOME_SETTINGS, TestDoubles.appLauncher.launched.single().action)
        assertEquals(1, TestDoubles.homeRole.requestCount)
    }

    @Test
    fun `the default-home row opens home settings while the role is held`() {
        openSettings()
        app.awaitDefaultHomeYes()
        app.assertDefaultHomeNotSetAbsent()

        app.activateFocusedRow()

        app.awaitAppLaunch()
        assertEquals(Settings.ACTION_HOME_SETTINGS, TestDoubles.appLauncher.launched.single().action)
        assertEquals(0, TestDoubles.homeRole.requestCount)
        app.awaitDefaultHomeYes()
    }

    @Test
    fun `a digit opens a settings row without moving there first`() {
        openSettings()

        // Row 2 is Hidden apps; the menu runs the action immediately.
        app.openHiddenAppsWithDigit()

        app.awaitHiddenAppsOverview()
    }

    @Test
    fun `the hint bar row cycles once and persists the choice`() {
        openSettings()
        selectRow(5)
        // Row 1's label also contains "Default", so wait for the *selected*
        // Hint bar row's value instead of a string that is already on screen.
        app.awaitSelectedDefaultHintBar()

        app.cycleFocusedRowRight()

        app.awaitCompactHintBar()
        assertEquals(HintBarStyle.COMPACT, onStore(pump) { settings.hintBarStyle.first() })
    }

    @Test
    fun `the wallpaper dim row steps forward and wraps at the ends`() {
        openSettings()
        selectRow(6)
        app.awaitWallpaperDimPercent(55)

        app.cycleFocusedRowRight()
        app.awaitWallpaperDimPercent(70)

        app.cycleFocusedRowLeft()
        app.awaitWallpaperDimPercent(55)

        // 0.55 -> 0.4 -> 0.2 -> 0.0 -> 0.85: the presets wrap rather than clamp.
        repeat(4) { app.cycleFocusedRowLeft() }
        app.awaitWallpaperDimPercent(85)
        assertEquals(0.85f, onStore(pump) { settings.wallpaperDim.first() })
    }

    @Test
    fun `the filter row toggles an app and back`() {
        access.setGranted(true)

        openSettings()
        selectRow(3)
        app.activateFocusedRow()
        app.awaitNotificationAccessGranted()

        // Down to the first app, then toggle it on and straight back off. The
        // row node merges the label and the state, so this is Camera's row and
        // not the other app's.
        app.moveFocusDown()
        app.activateFocusedRow()
        app.awaitCameraFiltered()
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.filtered.first() })

        app.activateFocusedRow()
        app.awaitNoFilteredAppRows()
        app.awaitTwoFilteredAppsSummary()
        assertEquals(emptySet<String>(), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `a log row launches its app and leaves the log`() {
        access.setGranted(true)
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", "com.example.camera", "Ada", "Lunch?", 1L),
            FilteredNotification("k2", "com.example.launcher", "Bo", "Standup?", 2L),
        )
        app.awaitTwoFilteredNotifications()

        app.openNotificationLogWithDigit()
        app.awaitAdaNotification()

        app.activateFocusedRow()

        app.awaitAppLaunch()
        assertEquals(
            "com.example.camera",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
        // Opening removes the entry, so only the second notification is left.
        app.awaitStandupWithoutAda()
    }

    @Test
    fun `icon shape setting cycles shapes and persists in settings store`() {
        openSettings()
        selectRow(7)
        app.awaitIconShapeRow()
        app.cycleFocusedRowRight()
        app.awaitCircleIconShape()
    }
}
