package com.crowleysimon.launcher

import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.lifecycle.Lifecycle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.assertConsumed
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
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
 * The keypad, at full strength: real `dispatchKeyEvent`, real repeats.
 *
 * For a launcher the keys *are* the product, and this tier is the only place
 * the split in `KeyRepeat` can be proved end to end — the action keys must
 * fire once however long they are held, the directions must keep firing. The
 * slots are pre-pinned through the real `SettingsStore` (a real DataStore over
 * a real file) so a digit press has something to launch, which is what makes
 * "acts exactly once" a countable assertion rather than a shrug.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class KeyPadFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { launcher.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp("com.example.camera", "Camera"),
            testApp("com.example.launcher", "Launcher"),
            testApp("com.example.maps", "Maps"),
            testApp("com.example.music", "Music"),
        )
        TestDoubles.packageSource.notifyChange()
        // Slots 1, 5 and 9: first, middle and last, so a digit that walked to
        // the wrong cell could not still find the right app.
        onStore(pump) {
            settings.assignSlot(0, "com.example.camera")
            settings.assignSlot(4, "com.example.launcher")
            settings.assignSlot(8, "com.example.music")
        }
        launcher.home.awaitTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `digit 1 launches the app in the first slot`() {
        launcher.press(KeyEvent.KEYCODE_1)

        launcher.awaitAppLaunch()
        assertEquals(
            "com.example.camera",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `a digit on a free tile opens the assign flow for that slot`() {
        // Slots 1, 5 and 9 are filled in setUp, so digit 2 lands on a free
        // tile: it must open All apps in assign mode rather than do nothing.
        launcher.press(KeyEvent.KEYCODE_2)

        launcher.slotPicker.awaitSlot(2)
        assertTrue("a free slot has nothing to launch", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `digit 5 moves the focus to its tile as well as launching it`() {
        launcher.home.assertTileSelected(0)

        launcher.press(KeyEvent.KEYCODE_5)

        launcher.awaitAppLaunch()
        assertEquals(
            "com.example.launcher",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
        launcher.home.assertTileSelected(4)
        launcher.home.assertTileNotSelected(0)
    }

    @Test
    fun `digit 9 launches the app in the last slot`() {
        launcher.press(KeyEvent.KEYCODE_9)

        launcher.awaitAppLaunch()
        assertEquals(
            "com.example.music",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
        launcher.home.assertTileSelected(8)
    }

    @Test
    fun `a held digit activates its slot once`() {
        launcher.hold(KeyEvent.KEYCODE_1)

        launcher.awaitAppLaunch()
        assertEquals(
            "a held 1 must not re-launch the app once per repeat",
            1,
            TestDoubles.appLauncher.launched.size,
        )
    }

    @Test
    fun `a digit that arrives mid-hold is ignored`() {
        // No initial press was delivered, so there is nothing to act on; the
        // repeat must not fire the shortcut on its own either.
        launcher.press(KeyEvent.KEYCODE_1, repeatCount = 3)

        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
        launcher.home.assertTileSelected(0)
        launcher.home.awaitPinned(1, "Camera")

        // Positive control: the same digit on its own DOES launch, so "ignored"
        // above means the repeat was rejected, not that digit 1 is dead.
        launcher.press(KeyEvent.KEYCODE_1)

        launcher.awaitAppLaunch()
        assertEquals(
            "com.example.camera",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `OK launches the focused slot`() {
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.awaitAppLaunch()
        assertEquals(
            "com.example.camera",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `the directions move the focus and ENTER launches the moved-to slot`() {
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.press(KeyEvent.KEYCODE_DPAD_RIGHT)
        launcher.home.assertTileSelected(4)
        launcher.home.assertTileNotSelected(0)

        launcher.press(KeyEvent.KEYCODE_ENTER)

        launcher.awaitAppLaunch()
        assertEquals(
            "com.example.launcher",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `a held OK launches the focused app once`() {
        launcher.hold(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.awaitAppLaunch()
        assertEquals(
            "a held OK must not re-launch the app once per repeat",
            1,
            TestDoubles.appLauncher.launched.size,
        )
    }

    @Test
    fun `a held OK on an empty slot opens the assign flow once`() {
        launcher.press(KeyEvent.KEYCODE_DPAD_RIGHT)
        launcher.home.awaitTileSelected(1)

        launcher.hold(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.slotPicker.awaitSlot(2)

        // One Back must be enough: a repeat that pushed the screen again would
        // leave the assign flow showing.
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile(1)
        launcher.slotPicker.assertSlotPromptAbsent(2)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `the directions wrap at the grid edges`() {
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.home.assertTileSelected(3)
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.home.assertTileSelected(6)
        // Down from the last row wraps back to the first.
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.home.assertTileSelected(0)
        // Left from the first column wraps to the last, Up from the top row
        // wraps to the bottom.
        launcher.press(KeyEvent.KEYCODE_DPAD_LEFT)
        launcher.home.assertTileSelected(2)
        launcher.press(KeyEvent.KEYCODE_DPAD_UP)
        launcher.home.assertTileSelected(8)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `digit 0 opens the notification log and Back returns to the grid`() {
        launcher.press(KeyEvent.KEYCODE_0)

        launcher.notificationLog.awaitAccessPrompt()
        launcher.notificationLog.assertNoFilteredNotificationsAbsent()

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()
    }

    @Test
    fun `a held 0 opens the log once`() {
        launcher.hold(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitAccessPrompt()

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()
    }

    @Test
    fun `a held pound opens the all-apps list once`() {
        launcher.hold(KeyEvent.KEYCODE_POUND)
        launcher.allApps.awaitSearchPrompt()

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()
    }

    @Test
    fun `star on a focused home tile opens app actions and settings without a long press`() {
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.press(KeyEvent.KEYCODE_DPAD_RIGHT)
        launcher.home.assertTileSelected(4)

        // The focused package's actions, reachable without a touch long press.
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.home.awaitHomeMenu("Launcher")

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.appActions.awaitMenuHeader()
        launcher.appActions.awaitAppSubtitle("Launcher")
        // Slot 5 is Launcher, so this row can only belong to that package.
        launcher.appActions.awaitRemoveFromSlot(5)

        // App actions -> Home menu -> Home.
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitHomeMenu("Launcher")
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile(4)
        launcher.home.assertTileSelected(4)

        // The second row keeps Settings one Down and OK away.
        launcher.settings.openFromHomeMenu()

        assertTrue("this route must not launch the app", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `a held star opens the home menu once and Back closes it`() {
        launcher.hold(KeyEvent.KEYCODE_STAR)
        launcher.home.awaitHomeMenu("Camera")

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()
    }

    @Test
    fun `Call opens the dialer`() {
        launcher.press(KeyEvent.KEYCODE_CALL)

        launcher.awaitAppLaunch()
        assertEquals(Intent.ACTION_DIAL, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `a held Call opens the dialer once`() {
        launcher.hold(KeyEvent.KEYCODE_CALL)

        launcher.awaitAppLaunch()
        assertEquals(
            "a held Call must not re-open the dialer once per repeat",
            1,
            TestDoubles.appLauncher.launched.size,
        )
    }

    @Test
    fun `Call opens the dialer from Settings`() {
        launcher.settings.openFromHomeMenu()

        launcher.press(KeyEvent.KEYCODE_CALL)

        launcher.awaitAppLaunch()
        assertEquals(Intent.ACTION_DIAL, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `a held Call on Settings opens the dialer once`() {
        launcher.settings.openFromHomeMenu()

        launcher.hold(KeyEvent.KEYCODE_CALL)

        launcher.awaitAppLaunch()
        assertEquals(
            "a held Call on Settings must not re-open the dialer once per repeat",
            1,
            TestDoubles.appLauncher.launched.size,
        )
        assertEquals(Intent.ACTION_DIAL, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `Call opens the dialer from All apps`() {
        launcher.allApps.open()

        launcher.press(KeyEvent.KEYCODE_CALL)

        launcher.awaitAppLaunch()
        assertEquals(Intent.ACTION_DIAL, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `a held direction keeps moving the selection on a list`() {
        launcher.allApps.open()

        // One initial press plus two repeats: three rows down. Directions are
        // deliberately unguarded, so a guarded list would stop on row 2.
        launcher.hold(KeyEvent.KEYCODE_DPAD_DOWN, repeats = 2)

        launcher.allApps.awaitSelectedRow("Music")
        launcher.allApps.assertNoSelectedApp("Camera")
    }

    @Test
    fun `a held direction keeps moving the focus on the home grid`() {
        // The grid is the launcher's primary screen, and it is routed through
        // setDpadHandler rather than a Compose key handler, so it was the one
        // place a direction could be guarded without the rest of the family
        // noticing. Guideline 1 and KeyRepeat's KDoc both say do not.
        // The grid is 3x3. One initial press plus one repeat is two Downs, so
        // tile-0 -> tile-3 -> tile-6. A guarded grid would have stopped at
        // tile-3, which is the difference this asserts.
        launcher.home.awaitTile()
        launcher.hold(KeyEvent.KEYCODE_DPAD_DOWN, repeats = 1)

        launcher.home.assertTileSelected(6)
        launcher.home.assertTileNotSelected(3)
    }

    @Test
    fun `a held OK on a list row launches it once`() {
        launcher.allApps.open()

        launcher.hold(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.awaitAppLaunch()
        assertEquals(
            "a held OK must not re-confirm the row once per repeat",
            1,
            TestDoubles.appLauncher.launched.size,
        )
        assertEquals(
            "com.example.camera",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `a held number shortcut in a numbered menu runs the action once`() {
        launcher.allApps.open()
        launcher.press(KeyEvent.KEYCODE_STAR)
        // Camera is pinned to slot 1, so the menu opens on "Remove from slot 1".
        launcher.appActions.awaitRemoveFromSlot(1)

        // Menu rows: 1 move to slot, 2 remove from slot, 3 rename, 4 hide,
        // 5 filter, 6 app info, 7 uninstall. App info is the one that launches
        // something countable.
        launcher.hold(KeyEvent.KEYCODE_6)

        launcher.awaitAppLaunch()
        assertEquals(
            "a held 6 must not re-run the action once per repeat",
            1,
            TestDoubles.appLauncher.launched.size,
        )
        assertEquals(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            TestDoubles.appLauncher.launched.single().action,
        )
    }

    @Test
    fun `digits still type into the all-apps search while a slot is filled`() {
        // A filled grid must not turn the digits into a keypad: the search
        // screen owns them.
        launcher.allApps.open()
        launcher.typeDigits("52")

        launcher.allApps.awaitQuery("52")
        launcher.allApps.awaitApp("Launcher")
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun theGlobalKeysAreConsumedAndBackAtTheRootStillLeavesTheAppWhereItIs() {
        // Arrange: the root is the home grid, already reached in setUp.
        launcher.home.awaitTile()

        // Call is the primary global action: consumed, and it opens the dialer.
        assertConsumed(launcher.press(KeyEvent.KEYCODE_CALL), "Call at the root")
        launcher.awaitAppLaunch()

        // `*` opens the Home menu; Back returns to the grid.
        assertConsumed(launcher.press(KeyEvent.KEYCODE_STAR), "* at the root")
        launcher.home.awaitHomeMenu("Camera")
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()

        // `#` opens the all-apps list; Back returns to the grid.
        assertConsumed(launcher.press(KeyEvent.KEYCODE_POUND), "# at the root")
        launcher.allApps.awaitSearchPrompt()
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()

        // Back is deliberately NOT asserted as unconsumed. The Activity
        // boundary reports BACK as consumed in every app — the framework's own
        // key tracking claims it — so a non-consumption assertion could never
        // hold. Assert the consequence instead. Launcher is the one app whose
        // root Back does NOT finish it: `LauncherRoot`'s BackHandler is enabled
        // and, while the home role is held, deliberately no-ops (a launcher must
        // not close out from under the user). So the observable consequence here
        // is the opposite of the other apps' — `isFinishing` stays false — and
        // it is falsifiable: making root Back call `activity.finish()` turns the
        // assertion red (mutation-proven).
        launcher.press(KeyEvent.KEYCODE_BACK)
        assertEquals(Lifecycle.State.RESUMED, launcher.lifecycleState)
        launcher.home.awaitTile()
        assertFalse("Back at the root must not finish the home app", launcher.isFinishing)
    }
}
