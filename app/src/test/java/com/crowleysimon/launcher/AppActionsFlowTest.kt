package com.crowleysimon.launcher

import android.app.Application
import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.actions.AppActionsFlowRobot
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
    val appActions = AppActionsFlowRobot()

    @Inject
    lateinit var settings: SettingsStore

    @Before
    fun setUp() {
        hiltRule.inject()
        appActions.installApps(
            listOf(
                app("com.example.camera", "Camera"),
                app("com.example.launcher", "Launcher"),
                app("com.example.maps", "Maps"),
            ),
        )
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
    private val pump = { appActions.waitForIdle() }

    private fun dispatch(keyCode: Int) = appActions.press(keyCode)

    private fun openAllApps() = appActions.openAllApps()

    private fun openActions() = appActions.openActions()

    private fun slot(index: Int): String? = onStore(pump) { settings.slots.first()[index] }

    private fun labels(): Map<String, String> = onStore(pump) { settings.labels.first() }

    @Test
    fun `an app assigned through the UI lands in the real store and on the grid`() {
        // OK on the empty first slot opens the assign flow for slot 1.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        appActions.awaitText("Slot 1 · Choose an app")

        dispatch(KeyEvent.KEYCODE_2)
        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Camera")

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        appActions.awaitTag("tile-0")
        appActions.awaitText("1. Camera")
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
        appActions.awaitText("1 Launcher")

        // Walk every row: each Down scrolls the next numbered row into view, so
        // the absence of a tenth row and the occupant labels are both pinned.
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        appActions.awaitText("2 Empty")
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        appActions.awaitText("3 Maps")
        for (number in 4..9) {
            dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
            appActions.awaitText("$number Empty")
        }

        // Looking at the list assigned nothing.
        assertNull(slot(3))
        assertNull(slot(8))
    }

    @Test
    fun `a stored pin is read back and launches on its digit`() {
        onStore(pump) { settings.assignSlot(3, "com.example.maps") }
        appActions.awaitText("4. Maps")

        dispatch(KeyEvent.KEYCODE_4)

        appActions.awaitAppLaunch()
        assertEquals(
            "com.example.maps",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `the slot picker assigns the numbered slot and lands back in all apps`() {
        openActions()

        dispatch(KeyEvent.KEYCODE_1)
        appActions.awaitText("1 Empty")
        // The picker's subtitle names the app it is about to assign.
        appActions.awaitText("Camera", substring = true)

        dispatch(KeyEvent.KEYCODE_3)

        appActions.awaitText("All apps")
        assertEquals("com.example.camera", slot(2))
        // The row in All apps now carries the slot badge, and only that row
        // does: the row node merges the label and the badge into one node.
        appActions.assertRowHasLabelAndBadge("Camera", "3")
    }

    @Test
    fun `the slot picker exits to home and clears the query when opened from assign mode`() {
        // OK on the empty first slot opens All apps in assign mode for slot 1.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        appActions.awaitText("Slot 1 · Choose an app")

        dispatch(KeyEvent.KEYCODE_2)
        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Camera")

        dispatch(KeyEvent.KEYCODE_STAR)
        appActions.awaitText("Assign to slot", substring = true)

        dispatch(KeyEvent.KEYCODE_1)
        appActions.awaitText("1 Empty")

        dispatch(KeyEvent.KEYCODE_3)

        appActions.awaitTag("tile-0")
        appActions.awaitText("3. Camera")
        assertEquals("com.example.camera", slot(2))

        // Reopening All apps starts with a cleared query.
        openAllApps()
        appActions.awaitText("Maps")
    }

    @Test
    fun `removing a pin frees the slot and flips the action back`() {
        onStore(pump) { settings.assignSlot(0, "com.example.camera") }
        appActions.awaitText("1. Camera")

        openAllApps()
        dispatch(KeyEvent.KEYCODE_STAR)
        appActions.awaitText("Remove from slot 1", substring = true)

        dispatch(KeyEvent.KEYCODE_2)

        appActions.awaitNoText("Remove from slot 1", substring = true)
        dispatch(KeyEvent.KEYCODE_DPAD_UP)
        appActions.awaitText("Assign to slot", substring = true)
        assertNull(slot(0))
        // Back on the grid the tile is a placeholder again.
        dispatch(KeyEvent.KEYCODE_BACK)
        dispatch(KeyEvent.KEYCODE_BACK)
        appActions.awaitText("1. Assign")
    }

    @Test
    fun `hiding an app asks first then drops it from all apps and counts it in settings`() {
        openActions()

        // Row 3 is Hide; the first press only asks.
        dispatch(KeyEvent.KEYCODE_3)
        appActions.awaitText("Hide?")
        appActions.awaitText(
            "Camera will be removed from All apps. To bring it back, open Settings, then Hidden apps.",
        )
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })

        // Cancel leaves the app and the menu alone.
        appActions.clickText("Cancel")
        appActions.awaitNoText("Hide?")
        appActions.awaitText("3 Hide", substring = true)
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })

        // Confirming row 3 hides it and pops back to All apps. The dialog is its
        // own window, so click its destructive button; its text is the
        // unnumbered "Hide", while row 3 is numbered.
        dispatch(KeyEvent.KEYCODE_3)
        appActions.awaitText("Hide?")
        appActions.clickDialogAction("Hide")
        appActions.awaitText("Type digits to search")
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.hidden.first() })
        appActions.assertTextCount("Camera", 0)

        dispatch(KeyEvent.KEYCODE_BACK)
        dispatch(KeyEvent.KEYCODE_STAR)
        appActions.awaitText("1 hidden app", substring = true)
    }

    @Test
    fun `unhiding from the hidden screen brings the app back to all apps`() {
        onStore(pump) { settings.hide("com.example.camera") }

        dispatch(KeyEvent.KEYCODE_STAR)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        appActions.awaitText("Hidden apps")
        appActions.awaitText("1 hidden app", substring = true)
        appActions.awaitText("Camera")

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        appActions.awaitText("No hidden apps")
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })

        // Two Backs to leave Settings for the grid, then the list has it again.
        dispatch(KeyEvent.KEYCODE_BACK)
        dispatch(KeyEvent.KEYCODE_BACK)
        appActions.awaitTag("tile-0")
        openAllApps()
        appActions.awaitText("Camera")
    }

    @Test
    fun `filtering from the actions menu persists and flips the action`() {
        access.setGranted(true)
        openActions()

        // Row 4 is Filter notifications; the list re-renders as "Allow".
        dispatch(KeyEvent.KEYCODE_4)

        appActions.awaitText("Allow notifications", substring = true)
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `without notification access filtering is queued and the menu says so`() {
        access.setGranted(false)
        openActions()
        appActions.awaitText(
            "Filtering is queued until notification access is granted.",
            substring = true,
        )

        // The caveat takes height from the compact test screen, so row 4's
        // label can be below the fold. Its numbered shortcut still runs it.
        dispatch(KeyEvent.KEYCODE_4)

        appActions.awaitText("Allow notifications", substring = true)
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.filtered.first() })
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `renaming writes a custom label that the list and the menu both show`() {
        openActions()

        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Rename app")
        appActions.replaceRenameText("Photo")

        appActions.clickSaveHint()

        // Back on the actions menu, the row is now "Reset name" and the header
        // subtitle carries the custom name (with the header's two leading
        // spaces, hence the substring).
        appActions.awaitText("Reset name", substring = true)
        appActions.awaitText("Photo", substring = true)
        assertEquals("Photo", labels()["com.example.camera"])

        dispatch(KeyEvent.KEYCODE_BACK)
        appActions.awaitText("Photo")
        appActions.assertTextCount("Camera", 0)
    }

    @Test
    fun `a renamed app can be renamed again without resetting first`() {
        openActions()

        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Rename app")
        appActions.replaceRenameText("Photo")
        appActions.clickSaveHint()
        appActions.awaitText("Reset name", substring = true)
        assertEquals("Photo", labels()["com.example.camera"])

        // Row 2 is still Rename for a custom-labelled app, so a second rename
        // needs no Reset-name detour.
        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Rename app")
        appActions.replaceRenameText("Snap")
        appActions.clickSaveHint()

        appActions.awaitText("Reset name", substring = true)
        assertEquals("Snap", labels()["com.example.camera"])
        appActions.awaitText("Snap", substring = true)
    }

    @Test
    fun `the rename field takes focus on entry so the keypad can type`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Rename app")

        // The field owns focus the moment the screen opens (family §1 text
        // entry): without it the keypad has nowhere to type and the one
        // text-entry screen in the app is touch-only.
        appActions.assertRenameFieldFocused()

        // The pre-IME stage remains distinct from ordinary activity dispatch.
        val consumed = appActions.sendPreImeDigitOne()
        assertTrue("digit must be consumed before the IME", consumed)

        appActions.assertRenameFieldContains("1", substring = true)
    }

    @Test
    fun `the IME Done action on the rename field saves the name`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Rename app")

        appActions.replaceRenameText("Photo")
        // The IME action is the save path, not a click on the save row.
        appActions.saveRenameWithIme()

        // Save popped back to the actions menu, whose rename row has flipped.
        appActions.awaitText("Reset name", substring = true)
        assertEquals("Photo", labels()["com.example.camera"])
    }

    @Test
    fun `a number shortcut moves the highlight to its row`() {
        access.setGranted(true)
        openActions()

        // The menu opens with row 1 highlighted.
        appActions.assertRowSelected("Assign to slot", substring = true)

        // Row 4 is Filter notifications; running it stays on the menu, so the
        // selection move is still observable after the action has run.
        dispatch(KeyEvent.KEYCODE_4)
        appActions.awaitText("Allow notifications", substring = true)

        appActions.assertRowSelected("Allow notifications", substring = true)
        // A single highlight, and it is the numbered row's.
        appActions.assertExactlyOneSelectedRow()
    }

    @Test
    fun `the keypad belongs to the IME while renaming`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Rename app")

        dispatch(KeyEvent.KEYCODE_STAR)
        dispatch(KeyEvent.KEYCODE_POUND)
        // Call stays on the regular activity dispatch path at the IME gate.
        val callConsumed = appActions.sendCallAtImeGate()
        assertTrue("Call must be consumed at the IME gate", callConsumed)

        // Neither launcher shortcut may fire behind the keyboard.
        appActions.assertTextExists("Rename app")
        appActions.assertTextCount("Type digits to search", 0)
        appActions.assertAllTextCount("Default home", 0, substring = true)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `one Call press while renaming changes nothing and starts nothing`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Rename app")

        val (downConsumed, upConsumed) = appActions.sendCallDownAndUp()

        assertTrue("Call down must be consumed", downConsumed)
        assertTrue("Call up must be consumed", upConsumed)

        // One press leaves the rename screen, its field and its focus untouched.
        appActions.assertTextExists("Rename app")
        appActions.assertRenameFieldContains("Camera")
        appActions.assertRenameFieldFocused()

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
        appActions.awaitText("Uninstall?")
        appActions.awaitText("Camera will be removed from this phone.")

        appActions.clickText("Cancel")

        // The list scrolled to row 6, so assert on what is on screen: the
        // dialog is gone (its title and button were the other two "Uninstall"
        // nodes) and the menu underneath is still there.
        appActions.awaitNoText("Uninstall?")
        appActions.awaitText("App actions")
        appActions.assertAllTextCount("Uninstall", 1, substring = true)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `confirming the uninstall launches the package delete intent`() {
        openActions()

        dispatch(KeyEvent.KEYCODE_6)
        appActions.awaitText("Uninstall?")

        // The dialog is its own window, so the activity's key path cannot reach
        // it under Robolectric; click the destructive button instead.
        appActions.clickDialogAction("Uninstall")

        appActions.awaitAppLaunch()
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
        appActions.awaitText("Remove from slot 1", substring = true)

        dispatch(KeyEvent.KEYCODE_3)
        appActions.awaitText("Rename app")
        appActions.replaceRenameText("Photo")
        appActions.clickSaveHint()
        appActions.awaitText("Reset name", substring = true)

        dispatch(KeyEvent.KEYCODE_BACK)
        appActions.awaitText("Type digits to search")
        dispatch(KeyEvent.KEYCODE_BACK)

        // The tile carries the custom label and the installed name is gone.
        appActions.awaitText("1. Photo")
        appActions.assertTextCount("1. Camera", 0)
    }

    @Test
    fun `allowing notifications flips the row and clears the filter`() {
        access.setGranted(true)
        onStore(pump) { settings.filter("com.example.camera") }

        openActions()
        appActions.awaitText("Allow notifications", substring = true)

        // Row 4 is Allow notifications.
        dispatch(KeyEvent.KEYCODE_4)

        appActions.awaitText("Filter notifications", substring = true)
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
        appActions.awaitText("Hidden apps")

        appActions.awaitText("No hidden apps")
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.hidden.first() })
    }

    @Test
    fun `the rename screen prefills the installed label in the field and header`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Rename app")

        // The field is prefilled and the header's subtitle shows the installed
        // name, so the user edits from what exists rather than a blank field.
        appActions.assertRenameFieldContains("Camera")
        // The header subtitle carries two leading spaces (ScreenHeader), so it
        // is its own node; waiting for it pins the header half too.
        appActions.awaitText("  Camera")
    }

    @Test
    fun `the rename field caps a long name at 24 characters`() {
        openActions()
        dispatch(KeyEvent.KEYCODE_2)
        appActions.awaitText("Rename app")

        appActions.replaceRenameText("A".repeat(30))

        // The field holds exactly the cap, so no 25th character was written.
        appActions.assertRenameFieldContains("A".repeat(24))
    }

    @Test
    fun `a launch that fails is reported on the all-apps list`() {
        TestDoubles.appLauncher.succeed = false

        openAllApps()
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        appActions.awaitText("Couldn't open Camera")
    }
}
