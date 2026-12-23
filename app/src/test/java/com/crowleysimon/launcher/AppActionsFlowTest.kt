package com.crowleysimon.launcher

import android.app.Application
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.dispatchKeyPreIme
import com.crowleysimon.launcher.testing.onStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Per-app actions over the real graph: assign, remove, hide, filter, rename
 * and the uninstall confirm, plus the slot picker.
 *
 * Every menu is reached with the keypad and every menu row is run with its
 * number, so these exercise the numbered-menu wiring and not just the view
 * model behind it. The store assertions read the injected [SettingsStore] — a
 * real DataStore over a real file — so "it changed" means it was persisted,
 * not merely recomposed.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class AppActionsFlowTest {
    private val access = FakeNotificationAccess(initialGranted = false).also {
        TestDoubles.notificationAccess = it
    }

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
        )
        TestDoubles.packageSource.notifyChange()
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

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    private fun openAllApps() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }

    /** `#`, then `*` on the focused row: the first app, Camera, unpinned. */
    private fun openActions() {
        openAllApps()
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)
    }

    private fun slot(index: Int): String? = onStore(pump) { settings.slots.first()[index] }

    private fun labels(): Map<String, String> = onStore(pump) { settings.labels.first() }

    @Test
    fun `an app assigned through the UI lands in the real store and on the grid`() {
        // OK on the empty first slot opens the assign flow for slot 1.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Slot 1 · Choose an app"), 5_000)

        dispatch(KeyEvent.KEYCODE_2)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Camera"), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("1. Camera"), 5_000)
        assertEquals("com.example.camera", slot(0))
        assertNull(slot(1))
    }

    @Test
    fun `the slot picker lists nine numbered rows with occupants and empties`() {
        onStore(pump) {
            settings.assignSlot(0, "com.example.launcher")
            settings.assignSlot(2, "com.example.maps")
        }

        openActions()
        dispatch(KeyEvent.KEYCODE_1)
        composeRule.waitUntilExactlyOneExists(hasText("1 Launcher"), 5_000)

        // Walk every row: each Down scrolls the next numbered row into view, so
        // the absence of a tenth row and the occupant labels are both pinned.
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.waitUntilExactlyOneExists(hasText("2 Empty"), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.waitUntilExactlyOneExists(hasText("3 Maps"), 5_000)
        for (number in 4..9) {
            dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
            composeRule.waitUntilExactlyOneExists(hasText("$number Empty"), 5_000)
        }

        // Looking at the list assigned nothing.
        assertNull(slot(3))
        assertNull(slot(8))
    }

    @Test
    fun `a stored pin is read back and launches on its digit`() {
        onStore(pump) { settings.assignSlot(3, "com.example.maps") }
        composeRule.waitUntilExactlyOneExists(hasText("4. Maps"), 5_000)

        dispatch(KeyEvent.KEYCODE_4)

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(
            "com.example.maps",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `the slot picker assigns the numbered slot and lands back in all apps`() {
        openActions()

        dispatch(KeyEvent.KEYCODE_1)
        composeRule.waitUntilExactlyOneExists(hasText("1 Empty"), 5_000)
        // The picker's subtitle names the app it is about to assign.
        composeRule.waitUntilExactlyOneExists(hasText("Camera", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_3)

        composeRule.waitUntilExactlyOneExists(hasText("All apps"), 5_000)
        assertEquals("com.example.camera", slot(2))
        // The row in All apps now carries the slot badge, and only that row
        // does: the row node merges the label and the badge into one node.
        composeRule.onAllNodes(hasText("Camera") and hasText("3")).assertCountEquals(1)
    }

    @Test
    fun `the slot picker exits to home and clears the query when opened from assign mode`() {
        // OK on the empty first slot opens All apps in assign mode for slot 1.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Slot 1 · Choose an app"), 5_000)

        dispatch(KeyEvent.KEYCODE_2)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Camera"), 5_000)

        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_1)
        composeRule.waitUntilExactlyOneExists(hasText("1 Empty"), 5_000)

        dispatch(KeyEvent.KEYCODE_3)

        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("3. Camera"), 5_000)
        assertEquals("com.example.camera", slot(2))

        // Reopening All apps starts with a cleared query.
        openAllApps()
        composeRule.waitUntilExactlyOneExists(hasText("Maps"), 5_000)
    }

    @Test
    fun `removing a pin frees the slot and flips the action back`() {
        onStore(pump) { settings.assignSlot(0, "com.example.camera") }
        composeRule.waitUntilExactlyOneExists(hasText("1. Camera"), 5_000)

        openAllApps()
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Remove from slot 1", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_2)

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Remove from slot 1", substring = true)
                .fetchSemanticsNodes()
                .isEmpty()
        }
        dispatch(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)
        assertNull(slot(0))
        // Back on the grid the tile is a placeholder again.
        dispatch(KeyEvent.KEYCODE_BACK)
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("1. Assign"), 5_000)
    }

    @Test
    fun `hiding an app asks first then drops it from all apps and counts it in settings`() {
        openActions()

        // Row 3 is Hide; the first press only asks.
        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Hide?"), 5_000)
        composeRule.waitUntilExactlyOneExists(
            hasText(
                "Camera will be removed from All apps. To bring it back, open Settings, then Hidden apps.",
            ),
            5_000,
        )
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })

        // Cancel leaves the app and the menu alone.
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Hide?").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitUntilExactlyOneExists(hasText("3 Hide", substring = true), 5_000)
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })

        // Confirming row 3 hides it and pops back to All apps. The dialog is its
        // own window, so click its destructive button; its text is the
        // unnumbered "Hide", while row 3 is numbered.
        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Hide?"), 5_000)
        composeRule.onNode(hasText("Hide") and hasAnyAncestor(isDialog())).performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.hidden.first() })
        composeRule.onAllNodesWithText("Camera").assertCountEquals(0)

        dispatch(KeyEvent.KEYCODE_BACK)
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("1 hidden app", substring = true), 5_000)
    }

    @Test
    fun `unhiding from the hidden screen brings the app back to all apps`() {
        onStore(pump) { settings.hide("com.example.camera") }

        dispatch(KeyEvent.KEYCODE_STAR)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Hidden apps"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("1 hidden app", substring = true), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Camera"), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        composeRule.waitUntilExactlyOneExists(hasText("No hidden apps"), 5_000)
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })

        // Two Backs to leave Settings for the grid, then the list has it again.
        dispatch(KeyEvent.KEYCODE_BACK)
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        openAllApps()
        composeRule.waitUntilExactlyOneExists(hasText("Camera"), 5_000)
    }

    @Test
    fun `filtering from the actions menu persists and flips the action`() {
        access.setGranted(true)
        openActions()

        // Row 4 is Filter notifications; the list re-renders as "Allow".
        dispatch(KeyEvent.KEYCODE_4)

        composeRule.waitUntilExactlyOneExists(
            hasText("Allow notifications", substring = true),
            5_000,
        )
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `without notification access filtering is queued and the menu says so`() {
        access.setGranted(false)
        openActions()
        composeRule.waitUntilExactlyOneExists(
            hasText(
                "Filtering is queued until notification access is granted.",
                substring = true,
            ),
            5_000,
        )

        // The caveat takes height from the compact test screen, so row 4's
        // label can be below the fold. Its numbered shortcut still runs it.
        dispatch(KeyEvent.KEYCODE_4)

        composeRule.waitUntilExactlyOneExists(
            hasText("Allow notifications", substring = true),
            5_000,
        )
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.filtered.first() })
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `renaming writes a custom label that the list and the menu both show`() {
        openActions()

        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Photo")

        composeRule.onNodeWithTag("hint-OK").performClick()

        // Back on the actions menu, the row is now "Reset name" and the header
        // subtitle carries the custom name (with the header's two leading
        // spaces, hence the substring).
        composeRule.waitUntilExactlyOneExists(hasText("Reset name", substring = true), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Photo", substring = true), 5_000)
        assertEquals("Photo", labels()["com.example.camera"])

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("Photo"), 5_000)
        composeRule.onAllNodesWithText("Camera").assertCountEquals(0)
    }

    @Test
    fun `a renamed app can be renamed again without resetting first`() {
        openActions()

        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Photo")
        composeRule.onNodeWithTag("hint-OK").performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Reset name", substring = true), 5_000)
        assertEquals("Photo", labels()["com.example.camera"])

        // Row 2 is still Rename for a custom-labelled app, so a second rename
        // needs no Reset-name detour.
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Snap")
        composeRule.onNodeWithTag("hint-OK").performClick()

        composeRule.waitUntilExactlyOneExists(hasText("Reset name", substring = true), 5_000)
        assertEquals("Snap", labels()["com.example.camera"])
        composeRule.waitUntilExactlyOneExists(hasText("Snap", substring = true), 5_000)
    }

    @Test
    fun `the rename field takes focus on entry so the keypad can type`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)

        // The field owns focus the moment the screen opens (family §1 text
        // entry): without it the keypad has nowhere to type and the one
        // text-entry screen in the app is touch-only.
        composeRule.onNode(hasSetTextAction()).assertIsFocused()

        // And the focused field really receives the keypad: a digit dispatched
        // through the pre-IME stage (where TT9 would otherwise consume and
        // remap it) lands in the field. (The launcher's own digit shortcuts are
        // gated off while renaming; the candidate text could only gain a "1"
        // from the field.)
        val consumed = composeRule.runOnUiThread {
            composeRule.activity.dispatchKeyPreIme(KeyEvent.KEYCODE_1)
        }
        composeRule.waitForIdle()
        assertTrue("digit must be consumed before the IME", consumed)

        composeRule.onNode(hasSetTextAction()).assertTextContains("1", substring = true)
    }

    @Test
    fun `the IME Done action on the rename field saves the name`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)

        composeRule.onNode(hasSetTextAction()).performTextReplacement("Photo")
        // The IME action is the save path, not a click on the save row:
        // performTextReplacement bypasses the IME, so the Done action has to be
        // dispatched separately through the field's own semantics.
        composeRule.onNode(hasSetTextAction()).performImeAction()

        // Save popped back to the actions menu, whose rename row has flipped.
        composeRule.waitUntilExactlyOneExists(hasText("Reset name", substring = true), 5_000)
        assertEquals("Photo", labels()["com.example.camera"])
    }

    @Test
    fun `a number shortcut moves the highlight to its row`() {
        access.setGranted(true)
        openActions()

        // The menu opens with row 1 highlighted.
        composeRule.onNodeWithText("Assign to slot", substring = true).assertIsSelected()

        // Row 4 is Filter notifications; running it stays on the menu, so the
        // selection move is still observable after the action has run.
        dispatch(KeyEvent.KEYCODE_4)
        composeRule.waitUntilExactlyOneExists(hasText("Allow notifications", substring = true), 5_000)

        composeRule.onNodeWithText("Allow notifications", substring = true).assertIsSelected()
        // A single highlight, and it is the numbered row's.
        composeRule.onAllNodes(isSelected()).assertCountEquals(1)
    }

    @Test
    fun `the keypad belongs to the IME while renaming`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)

        dispatch(KeyEvent.KEYCODE_STAR)
        dispatch(KeyEvent.KEYCODE_POUND)
        // Call has no IME action, so the activity consumes it while the
        // shortcuts are off; falling through only opens the Phone chooser.
        val callConsumed = composeRule.runOnUiThread {
            composeRule.activity.dispatchKey(KeyEvent.KEYCODE_CALL)
        }
        assertTrue("Call must be consumed at the IME gate", callConsumed)

        // Neither launcher shortcut may fire behind the keyboard.
        composeRule.onNodeWithText("Rename app").assertExists()
        composeRule.onAllNodesWithText("Type digits to search").assertCountEquals(0)
        composeRule.onAllNodes(hasText("Default home", substring = true)).assertCountEquals(0)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `one Call press while renaming changes nothing and starts nothing`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)

        val (downConsumed, upConsumed) = composeRule.runOnUiThread {
            val downTime = SystemClock.uptimeMillis()
            val down = KeyEvent(
                downTime,
                downTime,
                KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_CALL,
                0,
            )
            val up = KeyEvent(
                downTime,
                downTime,
                KeyEvent.ACTION_UP,
                KeyEvent.KEYCODE_CALL,
                0,
            )
            val downHandled = composeRule.activity.dispatchKeyEvent(down)
            val upHandled = composeRule.activity.dispatchKeyEvent(up)
            downHandled to upHandled
        }
        composeRule.waitForIdle()

        assertTrue("Call down must be consumed", downConsumed)
        assertTrue("Call up must be consumed", upConsumed)

        // One press leaves the rename screen, its field and its focus untouched.
        composeRule.onNodeWithText("Rename app").assertExists()
        composeRule.onNode(hasSetTextAction()).assertTextContains("Camera")
        composeRule.onNode(hasSetTextAction()).assertIsFocused()

        // It starts nothing at all: neither the launcher's seam nor the platform.
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
        assertNull(
            "Call must start no activity",
            shadowOf(ApplicationProvider.getApplicationContext<Application>())
                .peekNextStartedActivity(),
        )
    }

    @Test
    fun `uninstall asks first and cancelling launches nothing`() {
        openActions()

        dispatch(KeyEvent.KEYCODE_6)
        composeRule.waitUntilExactlyOneExists(hasText("Uninstall?"), 5_000)
        composeRule.waitUntilExactlyOneExists(
            hasText("Camera will be removed from this phone."),
            5_000,
        )

        composeRule.onNodeWithText("Cancel").performClick()

        // The list scrolled to row 6, so assert on what is on screen: the
        // dialog is gone (its title and button were the other two "Uninstall"
        // nodes) and the menu underneath is still there.
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Uninstall?").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitUntilExactlyOneExists(hasText("App actions"), 5_000)
        composeRule.onAllNodes(hasText("Uninstall", substring = true)).assertCountEquals(1)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `confirming the uninstall launches the package delete intent`() {
        openActions()

        dispatch(KeyEvent.KEYCODE_6)
        composeRule.waitUntilExactlyOneExists(hasText("Uninstall?"), 5_000)

        // The dialog is its own window, so the activity's key path cannot reach
        // it under Robolectric; click the destructive button instead.
        composeRule.onNode(hasText("Uninstall") and hasAnyAncestor(isDialog())).performClick()

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(Intent.ACTION_DELETE, TestDoubles.appLauncher.launched.single().action)
        assertEquals(
            "package:com.example.camera",
            TestDoubles.appLauncher.launched.single().data?.toString(),
        )
    }

    @Test
    fun `a custom label shows on the grid tile`() {
        onStore(pump) { settings.assignSlot(0, "com.example.camera") }
        openAllApps()
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Remove from slot 1", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Photo")
        composeRule.onNodeWithTag("hint-OK").performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Reset name", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        dispatch(KeyEvent.KEYCODE_BACK)

        // The tile carries the custom label and the installed name is gone.
        composeRule.waitUntilExactlyOneExists(hasText("1. Photo"), 5_000)
        composeRule.onAllNodesWithText("1. Camera").assertCountEquals(0)
    }

    @Test
    fun `allowing notifications flips the row and clears the filter`() {
        access.setGranted(true)
        onStore(pump) { settings.filter("com.example.camera") }

        openActions()
        composeRule.waitUntilExactlyOneExists(hasText("Allow notifications", substring = true), 5_000)

        // Row 4 is Allow notifications.
        dispatch(KeyEvent.KEYCODE_4)

        composeRule.waitUntilExactlyOneExists(hasText("Filter notifications", substring = true), 5_000)
        assertEquals(emptySet<String>(), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `a hidden app that is uninstalled drops from the hidden list but stays hidden`() {
        onStore(pump) { settings.hide("com.example.camera") }
        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries
            .filterNot { it.packageName == "com.example.camera" }
        TestDoubles.packageSource.notifyChange()

        dispatch(KeyEvent.KEYCODE_STAR)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Hidden apps"), 5_000)

        composeRule.waitUntilExactlyOneExists(hasText("No hidden apps"), 5_000)
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.hidden.first() })
    }

    @Test
    fun `the rename screen prefills the installed label in the field and header`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)

        // The field is prefilled and the header's subtitle shows the installed
        // name, so the user edits from what exists rather than a blank field.
        composeRule.onNode(hasSetTextAction()).assertTextContains("Camera")
        // The header subtitle carries two leading spaces (ScreenHeader), so it
        // is its own node; waiting for it pins the header half too.
        composeRule.waitUntilExactlyOneExists(hasText("  Camera"), 5_000)
    }

    @Test
    fun `the rename field caps a long name at 24 characters`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)

        composeRule.onNode(hasSetTextAction()).performTextReplacement("A".repeat(30))

        // The field holds exactly the cap, so no 25th character was written.
        composeRule.onNode(hasSetTextAction()).assertTextContains("A".repeat(24))
    }

    @Test
    fun `a launch that fails is reported on the all-apps list`() {
        TestDoubles.appLauncher.succeed = false

        openAllApps()
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        composeRule.waitUntilExactlyOneExists(hasText("Couldn't open Camera"), 5_000)
    }
}
