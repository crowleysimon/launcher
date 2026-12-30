package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The catalogue changing underneath the UI: installs appear, uninstalls leave
 * placeholders, and a refresh mid-typing never loses the query. These are the
 * Review Focus inputs the unit suites do not exercise end to end.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class CatalogueRefreshFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val launcher = HomeActivityRobot()

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp("com.example.launcher", "Launcher"),
            testApp("com.example.camera", "Camera"),
        )
        TestDoubles.packageSource.notifyChange()
        launcher.waitForIdle()
        launcher.home.awaitTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `an install while the list is open adds the app`() {
        launcher.allApps.open()

        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries +
            testApp("com.example.maps", "Maps")
        TestDoubles.packageSource.notifyChange()

        launcher.allApps.awaitApp("Maps")
    }

    @Test
    fun `an uninstall while home is visible leaves a safe placeholder`() {
        // Pin Camera to slot 1 through the real assign flow.
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.slotPicker.awaitSlot(1)
        launcher.typeDigits("22")
        launcher.allApps.awaitApp("Camera")
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.home.awaitTile()
        launcher.home.awaitPinned(1, "Camera")

        // The app vanishes (uninstall/disable) while Home is showing.
        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries
            .filterNot { it.packageName == "com.example.camera" }
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitLabelGone("Camera")

        // Slot 1 now renders placeholders and pressing 1 must not crash or launch.
        launcher.home.assertAssignSlotCount(9)
        launcher.press(KeyEvent.KEYCODE_1)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
        launcher.home.awaitTile()
    }

    @Test
    fun `typing through a refresh keeps the query`() {
        launcher.allApps.open()

        launcher.press(KeyEvent.KEYCODE_5)
        TestDoubles.packageSource.notifyChange()
        launcher.press(KeyEvent.KEYCODE_2)

        launcher.allApps.awaitQuery("52")
        launcher.allApps.awaitApp("Launcher")
    }
}
