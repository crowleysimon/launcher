package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.homeactivity.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.homeactivity.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FAM-15: touch is a second input path. Integration previously clicked only
 * hints and dialog buttons; these are the row and tile taps through the real
 * activity, each matching what OK does on the same target.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class TouchPathFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val app = LauncherAppRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val launcher = HomeActivityRobot(app)

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        launcher.givenApps(
            testApp(CAMERA, "Camera"),
            testApp(MAPS, "Maps"),
        )
        launcher.home.awaitUnassigned()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `tapping a filled home tile launches it`() {
        launcher.store.assignSlot(settings, 0, CAMERA)
        launcher.home.awaitPinned(1, "Camera")

        launcher.home.clickTile(0)

        launcher.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(CAMERA, TestDoubles.appLauncher.launched.single().component?.packageName)
    }

    @Test
    fun `tapping an all-apps row launches it`() {
        launcher.allApps.open()

        launcher.allApps.clickRow("Camera")

        launcher.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(CAMERA, TestDoubles.appLauncher.launched.single().component?.packageName)
    }

    @Test
    fun `tapping a settings row opens it`() {
        launcher.settings.open()

        launcher.settings.clickRow("2 Hidden apps")

        launcher.hiddenApps.awaitOpen()
    }

    @Test
    fun `tapping a slot-picker row assigns the app there`() {
        launcher.allApps.open()
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.appActions.awaitOpen()
        launcher.press(KeyEvent.KEYCODE_1)
        launcher.slotPicker.awaitOption("2 Empty")

        launcher.slotPicker.clickOption("2 Empty")

        launcher.allApps.awaitSearchPrompt()
        assertEquals(CAMERA, launcher.store.slot(settings, 1))
    }

    @Test
    fun `tapping a hidden row unhides the app`() {
        launcher.store.hide(settings, CAMERA)

        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.hiddenApps.awaitOpen()

        launcher.hiddenApps.clickRow("Camera")

        launcher.hiddenApps.awaitNoHiddenApps()
        assertEquals(emptySet<String>(), launcher.store.hidden(settings))
    }

    @Test
    fun `tapping a log row opens it and removes the entry`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
        )
        launcher.notificationLog.awaitBadge(1)

        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitSender("Ada")

        launcher.notificationLog.clickSender("Ada")

        launcher.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(CAMERA, TestDoubles.appLauncher.launched.single().component?.packageName)
        launcher.notificationLog.awaitNoFilteredNotifications()
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}
