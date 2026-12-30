package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FAM-10: every pushed screen restores its previously focused row when
 * revisited, through the real activity and the per-screen saveable state
 * holder. Previously only All apps proved it.
 *
 * The selection is observed through `FocusableRow`'s new `Selected` semantics
 * (mirroring the Settings/Weather sibling); the mutation proof breaks that
 * observable and turns every test here red.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class FocusMemoryFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { launcher.waitForIdle() }

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp(CAMERA, "Camera"),
            testApp(MAPS, "Maps"),
        )
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun openFilterFromSettings() {
        launcher.settings.open()
        // Row 3 is Notification filter; the digit opens it without depending on
        // where the restored selection sits.
        launcher.press(KeyEvent.KEYCODE_3)
        launcher.notificationFilter.awaitOpen()
    }

    @Test
    fun `the home grid restores its focused tile after a detour`() {
        launcher.pressAll(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.home.assertTileSelected(6)

        launcher.allApps.open()
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()

        // Home was pushed off the tree and came back: the saveable focus index,
        // not the initial one, owns the highlight.
        launcher.home.assertTileSelected(6)
    }

    @Test
    fun `settings resets its focused row after being popped`() {
        launcher.settings.open()

        launcher.pressAll(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.settings.assertRowSelected("3 Notification filter")

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()

        launcher.settings.open()

        launcher.settings.assertRowSelected("1 Default home")
    }

    @Test
    fun `app actions resets its focused row after being popped`() {
        launcher.allApps.open()
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.appActions.awaitOpen()

        launcher.pressAll(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.appActions.assertRowSelected("3 Hide")

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.allApps.awaitSearchPrompt()
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.appActions.awaitOpen()

        launcher.appActions.assertRowSelected("1 Assign to slot")
    }

    @Test
    fun `hidden apps resets its focused row after being popped`() {
        onStore(pump) {
            settings.hide(CAMERA)
            settings.hide(MAPS)
        }

        launcher.settings.open()
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.hiddenApps.awaitOpen()

        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.hiddenApps.awaitSelectedApp("Maps")

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.settings.awaitRow("2 Hidden apps")
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.hiddenApps.awaitOpen()

        launcher.hiddenApps.awaitSelectedApp("Camera")
    }

    @Test
    fun `the notification filter resets its focused row after being popped`() {
        openFilterFromSettings()

        // Access row, then Camera, then Maps.
        launcher.pressAll(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.notificationFilter.assertRowSelected("Maps")

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.settings.awaitRow("3 Notification filter", substring = true)

        openFilterFromSettings()

        launcher.notificationFilter.assertRowNotSelected("Maps")
    }

    @Test
    fun `the notification log resets its focused row after being popped`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
            FilteredNotification("k2", MAPS, "Bo", "Standup?", 2L),
        )
        launcher.notificationLog.awaitBadge(2)

        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("Ada")
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.notificationLog.assertBodySelected("Standup?")

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()
        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("Ada")

        launcher.notificationLog.assertBodySelected("Lunch?")
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}
