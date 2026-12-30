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
        launcher.home.awaitUnassigned()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `tapping a filled home tile launches it`() {
        onStore(pump) { settings.assignSlot(0, CAMERA) }
        launcher.home.awaitPinned(1, "Camera")

        launcher.home.clickTile(0)

        launcher.awaitAppLaunch()
        assertEquals(CAMERA, TestDoubles.appLauncher.launched.single().component?.packageName)
    }

    @Test
    fun `tapping an all-apps row launches it`() {
        launcher.allApps.open()

        launcher.allApps.clickRow("Camera")

        launcher.awaitAppLaunch()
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
        assertEquals(CAMERA, onStore(pump) { settings.slots.first()[1] })
    }

    @Test
    fun `tapping a hidden row unhides the app`() {
        onStore(pump) { settings.hide(CAMERA) }

        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.hiddenApps.awaitOpen()

        launcher.hiddenApps.clickRow("Camera")

        launcher.hiddenApps.awaitNoHiddenApps()
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })
    }

    @Test
    fun `tapping a log row opens it and removes the entry`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
        )
        launcher.notificationLog.awaitBadge(1)

        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("Ada")

        launcher.notificationLog.clickEntry("Ada")

        launcher.awaitAppLaunch()
        assertEquals(CAMERA, TestDoubles.appLauncher.launched.single().component?.packageName)
        launcher.notificationLog.awaitNoFilteredNotifications()
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}
