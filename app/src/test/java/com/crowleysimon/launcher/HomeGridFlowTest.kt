package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.homeactivity.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.homeactivity.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Duration
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The home grid's own edges, none of which the keypad suites reach.
 *
 * `KeyPadFlowTest` is about keys; this is about everything else that can move
 * the launcher: Back at the root, a touch long-press on a tile, and the two
 * failure messages — a pin that will not launch and a phone with no dialer.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class HomeGridFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val app = LauncherAppRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val launcher = HomeActivityRobot(app)

    @Before
    fun setUp() {
        hiltRule.inject()
        launcher.givenApps(
            testApp("com.example.camera", "Camera"),
            testApp("com.example.maps", "Maps"),
        )
        launcher.store.assignSlot(settings, 0, "com.example.camera")
        launcher.home.awaitPinned(1, "Camera")
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `back at the root leaves the launcher open while it is the home app`() {
        launcher.press(KeyEvent.KEYCODE_BACK)

        // The product rule: pressing Home already leaves the launcher, so Back on
        // the grid must not close it out from under the user.
        launcher.home.awaitTile()
        assertFalse(
            "Back at the root must not finish the home app",
            launcher.isFinishing(),
        )
    }

    @Test
    fun `a pin that will not launch says so on the grid`() {
        TestDoubles.appLauncher.succeed = false

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.home.awaitLaunchFailure("Camera")
        // The grid is still usable behind the message.
        launcher.home.assertTileExists()
    }

    @Test
    fun `a launch error clears itself after a couple of seconds`() {
        TestDoubles.appLauncher.succeed = false

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.home.awaitLaunchFailure("Camera")

        // The message is transient: advance the main looper past the 2.5s delay
        // and it must be gone (and the grid usable again).
        launcher.advanceMainLooperBy(Duration.ofSeconds(3))

        launcher.home.assertLaunchFailureAbsent("Camera")
        launcher.home.assertTileExists()
    }

    @Test
    fun `a phone with no dialer says so when Call is pressed`() {
        TestDoubles.appLauncher.failActions = setOf(Intent.ACTION_DIAL)

        launcher.press(KeyEvent.KEYCODE_CALL)

        launcher.home.awaitDialerFailure()
        assertTrue("nothing may be launched", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `the dialer hint opens the dialer`() {
        // The hint bar is a touch surface as well as a legend, and "Call Dialer" is
        // the one hint with an action that is not reachable another way here.
        launcher.home.assertSingleHint("Call")
        launcher.home.clickHint("Dialer")

        launcher.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(Intent.ACTION_DIAL, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `long-pressing a tile opens that app's actions`() {
        // The only path to the per-app menu that is not the keypad: a touch
        // long-press, which no key test can reach.
        launcher.home.longPressTile(0)

        // Camera is pinned to slot 1, so its first row is the unpin action — the
        // menu is provably about the tile that was pressed. The row node merges its
        // number and its label, hence the substring.
        launcher.appActions.awaitRemoveFromSlot(1)
        // The long press is not also a tap.
        assertTrue("a long press must not launch the app", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `long-pressing an empty tile does nothing`() {
        // Positive control: a long-press on a FILLED tile does open its actions,
        // so the empty-tile absence below is "nothing to act on" rather than a
        // dead long-press that would pass this test whatever the code did.
        launcher.home.longPressTile(0)
        launcher.appActions.awaitRemoveFromSlot(1)
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()

        // There is no app to act on, so there is no menu; the press must not fall
        // through into the assign flow either.
        launcher.home.longPressTile(1)

        launcher.waitForIdle()
        launcher.slotPicker.assertSlotPromptAbsent(2)
        launcher.appActions.assertOpenActionAbsent()
    }
}
