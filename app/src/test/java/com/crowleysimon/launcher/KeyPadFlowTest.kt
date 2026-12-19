package com.crowleysimon.launcher

import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.assertConsumed
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.heldKeyEvents
import com.crowleysimon.launcher.testing.onStore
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
    val composeRule = createAndroidComposeRule<MainActivity>()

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
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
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
    private val pump = { composeRule.waitForIdle() }

    private fun dispatch(keyCode: Int, repeatCount: Int = 0) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode, repeatCount) }
        composeRule.waitForIdle()
    }

    private fun hold(keyCode: Int, repeats: Int = 3) {
        for (event in heldKeyEvents(keyCode, repeats)) {
            composeRule.runOnUiThread { composeRule.activity.dispatchKeyEvent(event) }
            composeRule.waitForIdle()
        }
    }

    /** [keyCode] through the real dispatch: did the app consume the press? */
    private fun keyConsumed(keyCode: Int, repeatCount: Int = 0): Boolean {
        var consumed = false
        composeRule.runOnUiThread { consumed = composeRule.activity.dispatchKey(keyCode, repeatCount) }
        composeRule.waitForIdle()
        return consumed
    }

    private fun awaitLaunch() = composeRule.waitUntil(5_000) {
        TestDoubles.appLauncher.launched.isNotEmpty()
    }

    private fun openAllApps() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }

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

        composeRule.waitUntilExactlyOneExists(hasText("Slot 2 · Choose an app"), 5_000)
        assertTrue("a free slot has nothing to launch", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `digit 5 moves the focus to its tile as well as launching it`() {
        composeRule.onNodeWithTag("tile-0").assertIsSelected()

        dispatch(KeyEvent.KEYCODE_5)

        awaitLaunch()
        assertEquals(
            "com.example.launcher",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
        composeRule.onNodeWithTag("tile-4").assertIsSelected()
        composeRule.onNodeWithTag("tile-0").assertIsNotSelected()
    }

    @Test
    fun `digit 9 launches the app in the last slot`() {
        dispatch(KeyEvent.KEYCODE_9)

        awaitLaunch()
        assertEquals(
            "com.example.music",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
        composeRule.onNodeWithTag("tile-8").assertIsSelected()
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
        composeRule.onNodeWithTag("tile-0").assertIsSelected()
        composeRule.waitUntilExactlyOneExists(hasText("1. Camera"), 5_000)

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
        composeRule.onNodeWithTag("tile-4").assertIsSelected()
        composeRule.onNodeWithTag("tile-0").assertIsNotSelected()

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
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-1") and isSelected(), 10_000)

        hold(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Slot 2 · Choose an app"), 5_000)

        // One Back must be enough: a repeat that pushed the screen again would
        // leave the assign flow showing.
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-1"), 5_000)
        composeRule.onAllNodesWithText("Slot 2 · Choose an app").assertCountEquals(0)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `the directions wrap at the grid edges`() {
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("tile-3").assertIsSelected()
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("tile-6").assertIsSelected()
        // Down from the last row wraps back to the first.
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("tile-0").assertIsSelected()
        // Left from the first column wraps to the last, Up from the top row
        // wraps to the bottom.
        dispatch(KeyEvent.KEYCODE_DPAD_LEFT)
        composeRule.onNodeWithTag("tile-2").assertIsSelected()
        dispatch(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.onNodeWithTag("tile-8").assertIsSelected()
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `digit 0 opens the notification log and Back returns to the grid`() {
        dispatch(KeyEvent.KEYCODE_0)

        composeRule.waitUntilExactlyOneExists(
            hasText("Grant notification access", substring = true),
            5_000,
        )
        composeRule.onAllNodesWithText("No filtered notifications").assertCountEquals(0)

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
    }

    @Test
    fun `a held 0 opens the log once`() {
        hold(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(
            hasText("Grant notification access", substring = true),
            5_000,
        )

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
    }

    @Test
    fun `a held pound opens the all-apps list once`() {
        hold(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
    }

    @Test
    fun `star on a focused home tile opens app actions and settings without a long press`() {
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.onNodeWithTag("tile-4").assertIsSelected()

        // The focused package's actions, reachable without a touch long press.
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Actions for Launcher", substring = true), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Launcher settings", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("App actions"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("  Launcher"), 5_000)
        // Slot 5 is Launcher, so this row can only belong to that package.
        composeRule.waitUntilExactlyOneExists(hasText("Remove from slot 5", substring = true), 5_000)

        // App actions -> Home menu -> Home.
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("Actions for Launcher", substring = true), 5_000)
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-4"), 5_000)
        composeRule.onNodeWithTag("tile-4").assertIsSelected()

        // The second row keeps Settings one Down and OK away.
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Launcher settings", substring = true), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)

        assertTrue("this route must not launch the app", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `a held star opens the home menu once and Back closes it`() {
        hold(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Actions for Camera", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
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

    private fun openSettings() {
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Launcher settings", substring = true), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)
    }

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

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Music") and isSelected())
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(hasText("Camera") and isSelected()).assertCountEquals(0)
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
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        hold(KeyEvent.KEYCODE_DPAD_DOWN, repeats = 1)

        composeRule.onNodeWithTag("tile-6").assertIsSelected()
        composeRule.onNodeWithTag("tile-3").assertIsNotSelected()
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
        composeRule.waitUntilExactlyOneExists(hasText("Remove from slot 1", substring = true), 5_000)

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
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        dispatch(KeyEvent.KEYCODE_5)
        dispatch(KeyEvent.KEYCODE_2)

        composeRule.waitUntilExactlyOneExists(hasText("52"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Launcher"), 5_000)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun theGlobalKeysAreConsumedAndBackAtTheRootStillLeavesTheAppWhereItIs() {
        // Arrange: the root is the home grid, already reached in setUp.
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

        // Call is the primary global action: consumed, and it opens the dialer.
        assertConsumed(keyConsumed(KeyEvent.KEYCODE_CALL), "Call at the root")
        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }

        // `*` opens the Home menu; Back returns to the grid.
        assertConsumed(keyConsumed(KeyEvent.KEYCODE_STAR), "* at the root")
        composeRule.waitUntilExactlyOneExists(hasText("Actions for Camera", substring = true), 5_000)
        keyConsumed(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

        // `#` opens the all-apps list; Back returns to the grid.
        assertConsumed(keyConsumed(KeyEvent.KEYCODE_POUND), "# at the root")
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        keyConsumed(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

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
        assertEquals(Lifecycle.State.RESUMED, composeRule.activity.lifecycle.currentState)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        assertFalse("Back at the root must not finish the home app", composeRule.activity.isFinishing)
    }
}
