package com.crowleysimon.launcher

import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.lifecycle.Lifecycle
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.assertConsumed
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.KeypadFlowRobot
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
    val keypad = KeypadFlowRobot()

    @Inject
    lateinit var settings: SettingsStore

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.example.camera", "Camera"),
            app("com.example.launcher", "Launcher"),
            app("com.example.maps", "Maps"),
            app("com.example.music", "Music"),
        )
        TestDoubles.packageSource.notifyChange()
        // Slots 1, 5 and 9: first, middle and last, so a digit that walked to
        // the wrong cell could not still find the right app.
        onStore(pump) {
            settings.assignSlot(0, "com.example.camera")
            settings.assignSlot(4, "com.example.launcher")
            settings.assignSlot(8, "com.example.music")
        }
        keypad.awaitTag("tile-0")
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

    private val pump = keypad.pump

    private fun dispatch(keyCode: Int, repeatCount: Int = 0) =
        keypad.dispatch(keyCode, repeatCount)

    private fun hold(keyCode: Int, repeats: Int = 3) = keypad.hold(keyCode, repeats)

    /** [keyCode] through the real dispatch: did the app consume the press? */
    private fun keyConsumed(keyCode: Int, repeatCount: Int = 0): Boolean =
        keypad.keyConsumed(keyCode, repeatCount)

    private fun awaitLaunch() = keypad.awaitLaunch()

    private fun openAllApps() = keypad.openAllApps()

    @Test
    fun `digit 1 launches the app in the first slot`() {
        dispatch(KeyEvent.KEYCODE_1)

        awaitLaunch()
        assertEquals(
            "com.example.camera",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `a digit on a free tile opens the assign flow for that slot`() {
        // Slots 1, 5 and 9 are filled in setUp, so digit 2 lands on a free
        // tile: it must open All apps in assign mode rather than do nothing.
        dispatch(KeyEvent.KEYCODE_2)

        keypad.awaitText("Slot 2 · Choose an app")
        assertTrue("a free slot has nothing to launch", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `digit 5 moves the focus to its tile as well as launching it`() {
        keypad.assertSelected("tile-0")

        dispatch(KeyEvent.KEYCODE_5)

        awaitLaunch()
        assertEquals(
            "com.example.launcher",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
        keypad.assertSelected("tile-4")
        keypad.assertNotSelected("tile-0")
    }

    @Test
    fun `digit 9 launches the app in the last slot`() {
        dispatch(KeyEvent.KEYCODE_9)

        awaitLaunch()
        assertEquals(
            "com.example.music",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
        keypad.assertSelected("tile-8")
    }

    @Test
    fun `a held digit activates its slot once`() {
        hold(KeyEvent.KEYCODE_1)

        awaitLaunch()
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
        dispatch(KeyEvent.KEYCODE_1, repeatCount = 3)

        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
        keypad.assertSelected("tile-0")
        keypad.awaitText("1. Camera")

        // Positive control: the same digit on its own DOES launch, so "ignored"
        // above means the repeat was rejected, not that digit 1 is dead.
        dispatch(KeyEvent.KEYCODE_1)

        awaitLaunch()
        assertEquals(
            "com.example.camera",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `OK launches the focused slot`() {
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        awaitLaunch()
        assertEquals(
            "com.example.camera",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `the directions move the focus and ENTER launches the moved-to slot`() {
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT)
        keypad.assertSelected("tile-4")
        keypad.assertNotSelected("tile-0")

        dispatch(KeyEvent.KEYCODE_ENTER)

        awaitLaunch()
        assertEquals(
            "com.example.launcher",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `a held OK launches the focused app once`() {
        hold(KeyEvent.KEYCODE_DPAD_CENTER)

        awaitLaunch()
        assertEquals(
            "a held OK must not re-launch the app once per repeat",
            1,
            TestDoubles.appLauncher.launched.size,
        )
    }

    @Test
    fun `a held OK on an empty slot opens the assign flow once`() {
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT)
        keypad.awaitSelectedTag("tile-1")

        hold(KeyEvent.KEYCODE_DPAD_CENTER)
        keypad.awaitText("Slot 2 · Choose an app")

        // One Back must be enough: a repeat that pushed the screen again would
        // leave the assign flow showing.
        dispatch(KeyEvent.KEYCODE_BACK)
        keypad.awaitTag("tile-1")
        keypad.assertTextCount("Slot 2 · Choose an app", 0)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `the directions wrap at the grid edges`() {
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        keypad.assertSelected("tile-3")
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        keypad.assertSelected("tile-6")
        // Down from the last row wraps back to the first.
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        keypad.assertSelected("tile-0")
        // Left from the first column wraps to the last, Up from the top row
        // wraps to the bottom.
        dispatch(KeyEvent.KEYCODE_DPAD_LEFT)
        keypad.assertSelected("tile-2")
        dispatch(KeyEvent.KEYCODE_DPAD_UP)
        keypad.assertSelected("tile-8")
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `digit 0 opens the notification log and Back returns to the grid`() {
        dispatch(KeyEvent.KEYCODE_0)

        keypad.awaitText(
            "Grant notification access",
            substring = true,
        )
        keypad.assertTextCount("No filtered notifications", 0)

        dispatch(KeyEvent.KEYCODE_BACK)
        keypad.awaitTag("tile-0")
    }

    @Test
    fun `a held 0 opens the log once`() {
        hold(KeyEvent.KEYCODE_0)
        keypad.awaitText(
            "Grant notification access",
            substring = true,
        )

        dispatch(KeyEvent.KEYCODE_BACK)
        keypad.awaitTag("tile-0")
    }

    @Test
    fun `a held pound opens the all-apps list once`() {
        hold(KeyEvent.KEYCODE_POUND)
        keypad.awaitText("Type digits to search")

        dispatch(KeyEvent.KEYCODE_BACK)
        keypad.awaitTag("tile-0")
    }

    @Test
    fun `star on a focused home tile opens app actions and settings without a long press`() {
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT)
        keypad.assertSelected("tile-4")

        // The focused package's actions, reachable without a touch long press.
        dispatch(KeyEvent.KEYCODE_STAR)
        keypad.awaitText("Actions for Launcher", substring = true)
        keypad.awaitText("Launcher settings", substring = true)

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        keypad.awaitText("App actions")
        keypad.awaitText("  Launcher")
        // Slot 5 is Launcher, so this row can only belong to that package.
        keypad.awaitText("Remove from slot 5", substring = true)

        // App actions -> Home menu -> Home.
        dispatch(KeyEvent.KEYCODE_BACK)
        keypad.awaitText("Actions for Launcher", substring = true)
        dispatch(KeyEvent.KEYCODE_BACK)
        keypad.awaitTag("tile-4")
        keypad.assertSelected("tile-4")

        // The second row keeps Settings one Down and OK away.
        dispatch(KeyEvent.KEYCODE_STAR)
        keypad.awaitText("Launcher settings", substring = true)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        keypad.awaitText("Default home", substring = true)

        assertTrue("this route must not launch the app", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `a held star opens the home menu once and Back closes it`() {
        hold(KeyEvent.KEYCODE_STAR)
        keypad.awaitText("Actions for Camera", substring = true)

        dispatch(KeyEvent.KEYCODE_BACK)
        keypad.awaitTag("tile-0")
    }

    @Test
    fun `Call opens the dialer`() {
        dispatch(KeyEvent.KEYCODE_CALL)

        awaitLaunch()
        assertEquals(Intent.ACTION_DIAL, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `a held Call opens the dialer once`() {
        hold(KeyEvent.KEYCODE_CALL)

        awaitLaunch()
        assertEquals(
            "a held Call must not re-open the dialer once per repeat",
            1,
            TestDoubles.appLauncher.launched.size,
        )
    }

    private fun openSettings() = keypad.openSettings()

    @Test
    fun `Call opens the dialer from Settings`() {
        openSettings()

        dispatch(KeyEvent.KEYCODE_CALL)

        awaitLaunch()
        assertEquals(Intent.ACTION_DIAL, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `a held Call on Settings opens the dialer once`() {
        openSettings()

        hold(KeyEvent.KEYCODE_CALL)

        awaitLaunch()
        assertEquals(
            "a held Call on Settings must not re-open the dialer once per repeat",
            1,
            TestDoubles.appLauncher.launched.size,
        )
        assertEquals(Intent.ACTION_DIAL, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `Call opens the dialer from All apps`() {
        openAllApps()

        dispatch(KeyEvent.KEYCODE_CALL)

        awaitLaunch()
        assertEquals(Intent.ACTION_DIAL, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `a held direction keeps moving the selection on a list`() {
        openAllApps()

        // One initial press plus two repeats: three rows down. Directions are
        // deliberately unguarded, so a guarded list would stop on row 2.
        hold(KeyEvent.KEYCODE_DPAD_DOWN, repeats = 2)

        keypad.awaitSelectedText("Music")
        keypad.assertSelectedTextCount("Camera", 0)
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
        keypad.awaitTag("tile-0")
        hold(KeyEvent.KEYCODE_DPAD_DOWN, repeats = 1)

        keypad.assertSelected("tile-6")
        keypad.assertNotSelected("tile-3")
    }

    @Test
    fun `a held OK on a list row launches it once`() {
        openAllApps()

        hold(KeyEvent.KEYCODE_DPAD_CENTER)

        awaitLaunch()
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
        openAllApps()
        dispatch(KeyEvent.KEYCODE_STAR)
        // Camera is pinned to slot 1, so the menu opens on "Remove from slot 1".
        keypad.awaitText("Remove from slot 1", substring = true)

        // Menu rows: 1 move to slot, 2 remove from slot, 3 rename, 4 hide,
        // 5 filter, 6 app info, 7 uninstall. App info is the one that launches
        // something countable.
        hold(KeyEvent.KEYCODE_6)

        awaitLaunch()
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
        dispatch(KeyEvent.KEYCODE_POUND)
        keypad.awaitText("Type digits to search")
        dispatch(KeyEvent.KEYCODE_5)
        dispatch(KeyEvent.KEYCODE_2)

        keypad.awaitText("52")
        keypad.awaitText("Launcher")
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun theGlobalKeysAreConsumedAndBackAtTheRootStillLeavesTheAppWhereItIs() {
        // Arrange: the root is the home grid, already reached in setUp.
        keypad.awaitTag("tile-0")

        // Call is the primary global action: consumed, and it opens the dialer.
        assertConsumed(keyConsumed(KeyEvent.KEYCODE_CALL), "Call at the root")
        awaitLaunch()

        // `*` opens the Home menu; Back returns to the grid.
        assertConsumed(keyConsumed(KeyEvent.KEYCODE_STAR), "* at the root")
        keypad.awaitText("Actions for Camera", substring = true)
        keyConsumed(KeyEvent.KEYCODE_BACK)
        keypad.awaitTag("tile-0")

        // `#` opens the all-apps list; Back returns to the grid.
        assertConsumed(keyConsumed(KeyEvent.KEYCODE_POUND), "# at the root")
        keypad.awaitText("Type digits to search")
        keyConsumed(KeyEvent.KEYCODE_BACK)
        keypad.awaitTag("tile-0")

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
        keyConsumed(KeyEvent.KEYCODE_BACK)
        assertEquals(Lifecycle.State.RESUMED, keypad.lifecycleState)
        keypad.awaitTag("tile-0")
        assertFalse("Back at the root must not finish the home app", keypad.isFinishing)
    }
}
