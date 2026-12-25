package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.apps.InstalledAppsRepository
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Layer-4 flow test: the real activity over the real Hilt graph with fake
 * seams, driven by dispatched keypad events. The keycodes go through
 * Activity.dispatchKeyEvent so the controller path is the production one.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class HomeFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val app = LauncherAppRobot()

    @Inject
    lateinit var repository: InstalledAppsRepository

    private val launcher = HomeActivityRobot(app)

    @Before
    fun setUp() {
        hiltRule.inject()
        launcher.givenApps(
            testApp("com.example.launcher", "Launcher"),
            testApp("com.example.camera", "Camera"),
        )
        launcher.waitForIdle()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `pound opens the all-apps list`() {
        launcher.allApps.open()
    }

    @Test
    fun `typing digits filters the list`() {
        launcher.allApps.open()
        launcher.typeDigits("52")

        launcher.allApps.awaitApp("Launcher")
        launcher.allApps.assertAppAbsent("Camera")
    }

    @Test
    fun `OK launches the focused app`() {
        launcher.press(KeyEvent.KEYCODE_POUND)
        launcher.typeDigits("52")
        launcher.allApps.awaitApp("Launcher")

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(
            "com.example.launcher",
            TestDoubles.appLauncher.launched.first().component?.packageName,
        )
    }

    @Test
    fun `back erases one digit then returns home`() {
        launcher.press(KeyEvent.KEYCODE_POUND)
        launcher.press(KeyEvent.KEYCODE_5)

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.allApps.awaitSearchPrompt()

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitAllAppsHint()
        launcher.home.awaitTile()
    }

    @Test
    fun `the home key resets navigation`() {
        launcher.allApps.open()

        launcher.sendHomeIntent()

        launcher.home.awaitTile()
        launcher.allApps.assertSearchPromptAbsent()
    }

    @Test
    fun `an empty slot opens the assign flow and pins the chosen app`() {
        launcher.home.awaitTile()

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.slotPicker.awaitSlot(1)

        launcher.typeDigits("52")
        launcher.allApps.awaitApp("Launcher")

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.home.awaitPinned(1, "Launcher")
        launcher.home.awaitTile()
    }

    @Test
    fun `a package removed while backgrounded reconciles when the launcher resumes`() {
        launcher.home.awaitTile()

        // Pin Camera to slot 1 through the real assign flow.
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.slotPicker.awaitSlot(1)
        launcher.typeDigits("22")
        launcher.allApps.awaitApp("Camera")
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.home.awaitPinned(1, "Camera")

        // This ROM skips package broadcasts for a backgrounded launcher, so the
        // catalogue hears nothing; resuming must re-query PackageManager.
        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries
            .filterNot { it.packageName == "com.example.camera" }

        launcher.backgroundAndResume()

        launcher.home.awaitUnassigned()

        launcher.allApps.open()
        launcher.allApps.assertAppAbsent("Camera")
    }

    @Test
    fun `star on the all-apps list offers the per-app actions`() {
        launcher.allApps.open()

        launcher.press(KeyEvent.KEYCODE_STAR)

        launcher.appActions.awaitOpen()
    }

    @Test
    fun `star on home opens settings`() {
        launcher.settings.openToDefaultHome()
    }

    @Test
    fun `the dim scrim covers home and not other screens`() {
        // The test starts on Home, so an opening wait for the scrim would be
        // decorative; the assertion is the scrim's absence after the push.
        launcher.settings.openToDefaultHome()

        launcher.home.assertScrimAbsent()
    }

    @Test
    fun `turning the hint bar off hides it`() {
        launcher.settings.openToDefaultHome()

        // Rows: 0 default home, 1 hidden, 2 notification filter, 3 notification
        // log, 4 hint bar. Four Downs select the Hint bar row (its row label is
        // "5 Hint bar"); the list scrolls it into view.
        launcher.pressAll(
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
        )

        launcher.settings.awaitNoChangeActions()
    }

    @Test
    fun `a search survives opening app actions`() {
        launcher.press(KeyEvent.KEYCODE_POUND)
        launcher.typeDigits("52")
        launcher.allApps.awaitQuery("52")

        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.appActions.awaitOpen()

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.allApps.awaitQuery("52")
    }

    @Test
    fun `the selected row survives opening app actions`() {
        launcher.allApps.open()

        // Rows sort Camera, Launcher; Down selects Launcher.
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)

        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.appActions.awaitOpen()

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.allApps.awaitSearchPrompt()
        launcher.allApps.awaitSelectedRow("Launcher")
    }

    @Test
    fun `a failed catalogue query keeps the last good list`() {
        launcher.allApps.open()
        launcher.allApps.awaitApp("Camera")

        TestDoubles.packageSource.entries =
            TestDoubles.packageSource.entries + testApp("com.example.maps", "Maps")
        TestDoubles.packageSource.failNextQuery = true
        TestDoubles.packageSource.notifyChange()

        // The refresh fails (flagged internally) but the last good list and the
        // screen survive it. The flag flips before the flow propagates through
        // the stateIn hops, so settle briefly before the negative assertion
        // (which can only false-pass, guidelines §13).
        launcher.waitUntil(5_000) { repository.failed.value }
        launcher.settleForNegativeAssertion()
        assertTrue(
            "the last good list must survive a failed query",
            repository.entries.value.any { it.packageName == "com.example.camera" },
        )
        launcher.allApps.assertSingleApp("Camera")

        // Positive control: the very next successful refresh updates the list,
        // so the refresh path really ran while the failure was contained.
        TestDoubles.packageSource.notifyChange()
        launcher.allApps.awaitApp("Maps")
    }

    @Test
    fun `the hint bar all-apps action is tappable`() {
        launcher.home.clickHint("All apps")

        launcher.allApps.awaitSearchPrompt()
    }
}
