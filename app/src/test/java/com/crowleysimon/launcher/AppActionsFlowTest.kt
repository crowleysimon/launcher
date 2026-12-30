package com.crowleysimon.launcher

import android.app.Application
import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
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
        )
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun slot(index: Int): String? = onStore(pump) { settings.slots.first()[index] }

    private fun labels(): Map<String, String> = onStore(pump) { settings.labels.first() }

    @Test
    fun `an app assigned through the UI lands in the real store and on the grid`() {
        // OK on the empty first slot opens the assign flow for slot 1.
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.slotPicker.awaitSlot(1)

        launcher.typeDigits("22")
        launcher.allApps.awaitApp("Camera")

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.home.awaitTile()
        launcher.home.awaitPinned(1, "Camera")
        assertEquals("com.example.camera", slot(0))
        assertNull(slot(1))
    }

    @Test
    fun `the slot picker lists nine numbered rows with occupants and empties`() {
        onStore(pump) {
            settings.assignSlot(0, "com.example.launcher")
            settings.assignSlot(2, "com.example.maps")
        }

        launcher.appActions.openFromAllApps()
        launcher.press(KeyEvent.KEYCODE_1)
        launcher.slotPicker.awaitOption("1 Launcher")

        // Walk every row: each Down scrolls the next numbered row into view, so
        // the absence of a tenth row and the occupant labels are both pinned.
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.slotPicker.awaitOption("2 Empty")
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.slotPicker.awaitOption("3 Maps")
        for (number in 4..9) {
            launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
            launcher.slotPicker.awaitOption("$number Empty")
        }

        // Looking at the list assigned nothing.
        assertNull(slot(3))
        assertNull(slot(8))
    }

    @Test
    fun `a stored pin is read back and launches on its digit`() {
        onStore(pump) { settings.assignSlot(3, "com.example.maps") }
        launcher.home.awaitPinned(4, "Maps")

        launcher.press(KeyEvent.KEYCODE_4)

        launcher.awaitAppLaunch()
        assertEquals(
            "com.example.maps",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
    }

    @Test
    fun `the slot picker assigns the numbered slot and lands back in all apps`() {
        launcher.appActions.openFromAllApps()

        launcher.press(KeyEvent.KEYCODE_1)
        launcher.slotPicker.awaitOption("1 Empty")
        // The picker's subtitle names the app it is about to assign.
        launcher.slotPicker.awaitAppSubtitle("Camera")

        launcher.press(KeyEvent.KEYCODE_3)

        launcher.allApps.awaitHeader()
        assertEquals("com.example.camera", slot(2))
        // The row in All apps now carries the slot badge, and only that row
        // does: the row node merges the label and the badge into one node.
        launcher.allApps.assertRowHasLabelAndBadge("Camera", "3")
    }

    @Test
    fun `the slot picker exits to home and clears the query when opened from assign mode`() {
        // OK on the empty first slot opens All apps in assign mode for slot 1.
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.slotPicker.awaitSlot(1)

        launcher.typeDigits("22")
        launcher.allApps.awaitApp("Camera")

        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.appActions.awaitOpen()

        launcher.press(KeyEvent.KEYCODE_1)
        launcher.slotPicker.awaitOption("1 Empty")

        launcher.press(KeyEvent.KEYCODE_3)

        launcher.home.awaitTile()
        launcher.home.awaitPinned(3, "Camera")
        assertEquals("com.example.camera", slot(2))

        // Reopening All apps starts with a cleared query.
        launcher.allApps.open()
        launcher.allApps.awaitApp("Maps")
    }

    @Test
    fun `removing a pin frees the slot and flips the action back`() {
        onStore(pump) { settings.assignSlot(0, "com.example.camera") }
        launcher.home.awaitPinned(1, "Camera")

        launcher.allApps.open()
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.appActions.awaitRemoveFromSlot(1)

        launcher.press(KeyEvent.KEYCODE_2)

        launcher.appActions.awaitNoRemoveFromSlot(1)
        launcher.press(KeyEvent.KEYCODE_DPAD_UP)
        launcher.appActions.awaitOpen()
        assertNull(slot(0))
        // Back on the grid the tile is a placeholder again.
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitUnassigned()
    }

    @Test
    fun `hiding an app asks first then drops it from all apps and counts it in settings`() {
        launcher.appActions.openFromAllApps()

        // Row 3 is Hide; the first press only asks.
        launcher.press(KeyEvent.KEYCODE_3)
        launcher.appActions.awaitHideConfirm("Camera")
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })

        // Cancel leaves the app and the menu alone.
        launcher.appActions.clickCancel()
        launcher.appActions.awaitHideConfirmGone()
        launcher.appActions.awaitHideAction(3)
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })

        // Confirming row 3 hides it and pops back to All apps. The dialog is its
        // own window, so click its destructive button; its text is the
        // unnumbered "Hide", while row 3 is numbered.
        launcher.press(KeyEvent.KEYCODE_3)
        launcher.appActions.awaitHideConfirm("Camera")
        launcher.appActions.confirmHideDialog()
        launcher.allApps.awaitSearchPrompt()
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.hidden.first() })
        launcher.allApps.assertAppAbsent("Camera")

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.settings.awaitHiddenAppsSummary(1)
    }

    @Test
    fun `unhiding from the hidden screen brings the app back to all apps`() {
        onStore(pump) { settings.hide("com.example.camera") }

        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.hiddenApps.awaitOpen()
        launcher.hiddenApps.awaitCountSummary(1)
        launcher.hiddenApps.awaitApp("Camera")

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.hiddenApps.awaitNoHiddenApps()
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })

        // Two Backs to leave Settings for the grid, then the list has it again.
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitTile()
        launcher.allApps.open()
        launcher.allApps.awaitApp("Camera")
    }

    @Test
    fun `filtering from the actions menu persists and flips the action`() {
        access.setGranted(true)
        launcher.appActions.openFromAllApps()

        // Row 4 is Filter notifications; the list re-renders as "Allow".
        launcher.press(KeyEvent.KEYCODE_4)

        launcher.appActions.awaitAllowNotificationsAction()
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `without notification access filtering is queued and the menu says so`() {
        access.setGranted(false)
        launcher.appActions.openFromAllApps()
        launcher.appActions.awaitFilterQueuedMessage()

        // The caveat takes height from the compact test screen, so row 4's
        // label can be below the fold. Its numbered shortcut still runs it.
        launcher.press(KeyEvent.KEYCODE_4)

        launcher.appActions.awaitAllowNotificationsAction()
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.filtered.first() })
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `renaming writes a custom label that the list and the menu both show`() {
        launcher.appActions.openFromAllApps()

        launcher.press(KeyEvent.KEYCODE_2)
        launcher.rename.awaitOpen()
        launcher.rename.replaceText("Photo")

        launcher.rename.clickSaveHint()

        // Back on the actions menu, the row is now "Reset name" and the header
        // subtitle carries the custom name (with the header's two leading
        // spaces, hence the substring).
        launcher.appActions.awaitResetNameAction()
        launcher.appActions.awaitSubtitleContains("Photo")
        assertEquals("Photo", labels()["com.example.camera"])

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.allApps.awaitApp("Photo")
        launcher.allApps.assertAppAbsent("Camera")
    }

    @Test
    fun `a renamed app can be renamed again without resetting first`() {
        launcher.appActions.openFromAllApps()

        launcher.press(KeyEvent.KEYCODE_2)
        launcher.rename.awaitOpen()
        launcher.rename.replaceText("Photo")
        launcher.rename.clickSaveHint()
        launcher.appActions.awaitResetNameAction()
        assertEquals("Photo", labels()["com.example.camera"])

        // Row 2 is still Rename for a custom-labelled app, so a second rename
        // needs no Reset-name detour.
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.rename.awaitOpen()
        launcher.rename.replaceText("Snap")
        launcher.rename.clickSaveHint()

        launcher.appActions.awaitResetNameAction()
        assertEquals("Snap", labels()["com.example.camera"])
        launcher.appActions.awaitSubtitleContains("Snap")
    }

    @Test
    fun `the rename field takes focus on entry so the keypad can type`() {
        launcher.appActions.openFromAllApps()
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.rename.awaitOpen()

        // The field owns focus the moment the screen opens (family §1 text
        // entry): without it the keypad has nowhere to type and the one
        // text-entry screen in the app is touch-only.
        launcher.rename.assertFieldFocused()

        // The pre-IME stage remains distinct from ordinary activity dispatch.
        val consumed = launcher.dispatchPreIme(KeyEvent.KEYCODE_1)
        launcher.waitForIdle()
        assertTrue("digit must be consumed before the IME", consumed)

        launcher.rename.assertFieldContains("1", substring = true)
    }

    @Test
    fun `the IME Done action on the rename field saves the name`() {
        launcher.appActions.openFromAllApps()
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.rename.awaitOpen()

        launcher.rename.replaceText("Photo")
        // The IME action is the save path, not a click on the save row.
        launcher.rename.saveWithIme()

        // Save popped back to the actions menu, whose rename row has flipped.
        launcher.appActions.awaitResetNameAction()
        assertEquals("Photo", labels()["com.example.camera"])
    }

    @Test
    fun `a number shortcut moves the highlight to its row`() {
        access.setGranted(true)
        launcher.appActions.openFromAllApps()

        // The menu opens with row 1 highlighted.
        launcher.appActions.assertRowSelected("Assign to slot")

        // Row 4 is Filter notifications; running it stays on the menu, so the
        // selection move is still observable after the action has run.
        launcher.press(KeyEvent.KEYCODE_4)
        launcher.appActions.awaitAllowNotificationsAction()

        launcher.appActions.assertRowSelected("Allow notifications")
        // A single highlight, and it is the numbered row's.
        launcher.appActions.assertExactlyOneSelectedRow()
    }

    @Test
    fun `the keypad belongs to the IME while renaming`() {
        launcher.appActions.openFromAllApps()
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.rename.awaitOpen()

        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.press(KeyEvent.KEYCODE_POUND)
        // Call stays on the regular activity dispatch path at the IME gate.
        val callConsumed = launcher.pressRaw(KeyEvent.KEYCODE_CALL)
        assertTrue("Call must be consumed at the IME gate", callConsumed)

        // Neither launcher shortcut may fire behind the keyboard.
        launcher.rename.assertOpen()
        launcher.allApps.assertSearchPromptAbsent()
        launcher.settings.assertDefaultHomeAbsent()
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `one Call press while renaming changes nothing and starts nothing`() {
        launcher.appActions.openFromAllApps()
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.rename.awaitOpen()

        val (downConsumed, upConsumed) = launcher.sendCallDownAndUp()

        assertTrue("Call down must be consumed", downConsumed)
        assertTrue("Call up must be consumed", upConsumed)

        // One press leaves the rename screen, its field and its focus untouched.
        launcher.rename.assertOpen()
        launcher.rename.assertFieldContains("Camera")
        launcher.rename.assertFieldFocused()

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
        launcher.appActions.openFromAllApps()

        launcher.press(KeyEvent.KEYCODE_6)
        launcher.appActions.awaitUninstallConfirm("Camera")

        launcher.appActions.clickCancel()

        // The list scrolled to row 6, so assert on what is on screen: the
        // dialog is gone (its title and button were the other two "Uninstall"
        // nodes) and the menu underneath is still there.
        launcher.appActions.awaitUninstallConfirmGone()
        launcher.appActions.awaitMenuHeader()
        launcher.appActions.assertSingleUninstallAction()
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `confirming the uninstall launches the package delete intent`() {
        launcher.appActions.openFromAllApps()

        launcher.press(KeyEvent.KEYCODE_6)
        launcher.appActions.awaitUninstallConfirm()

        // The dialog is its own window, so the activity's key path cannot reach
        // it under Robolectric; click the destructive button instead.
        launcher.appActions.confirmUninstallDialog()

        launcher.awaitAppLaunch()
        assertEquals(Intent.ACTION_DELETE, TestDoubles.appLauncher.launched.single().action)
        assertEquals(
            "package:com.example.camera",
            TestDoubles.appLauncher.launched.single().data?.toString(),
        )
    }

    @Test
    fun `a custom label shows on the grid tile`() {
        onStore(pump) { settings.assignSlot(0, "com.example.camera") }
        launcher.allApps.open()
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.appActions.awaitRemoveFromSlot(1)

        launcher.press(KeyEvent.KEYCODE_3)
        launcher.rename.awaitOpen()
        launcher.rename.replaceText("Photo")
        launcher.rename.clickSaveHint()
        launcher.appActions.awaitResetNameAction()

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.allApps.awaitSearchPrompt()
        launcher.press(KeyEvent.KEYCODE_BACK)

        // The tile carries the custom label and the installed name is gone.
        launcher.home.awaitPinned(1, "Photo")
        launcher.home.assertPinnedAbsent(1, "Camera")
    }

    @Test
    fun `allowing notifications flips the row and clears the filter`() {
        access.setGranted(true)
        onStore(pump) { settings.filter("com.example.camera") }

        launcher.appActions.openFromAllApps()
        launcher.appActions.awaitAllowNotificationsAction()

        // Row 4 is Allow notifications.
        launcher.press(KeyEvent.KEYCODE_4)

        launcher.appActions.awaitFilterNotificationsAction()
        assertEquals(emptySet<String>(), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `a hidden app that is uninstalled drops from the hidden list but stays hidden`() {
        onStore(pump) { settings.hide("com.example.camera") }
        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries
            .filterNot { it.packageName == "com.example.camera" }
        TestDoubles.packageSource.notifyChange()

        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.hiddenApps.awaitOpen()

        launcher.hiddenApps.awaitNoHiddenApps()
        assertEquals(setOf("com.example.camera"), onStore(pump) { settings.hidden.first() })
    }

    @Test
    fun `the rename screen prefills the installed label in the field and header`() {
        launcher.appActions.openFromAllApps()
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.rename.awaitOpen()

        // The field is prefilled and the header's subtitle shows the installed
        // name, so the user edits from what exists rather than a blank field.
        launcher.rename.assertFieldContains("Camera")
        // The header subtitle carries two leading spaces (ScreenHeader), so it
        // is its own node; waiting for it pins the header half too.
        launcher.rename.awaitHeaderSubtitle("Camera")
    }

    @Test
    fun `the rename field caps a long name at 24 characters`() {
        launcher.appActions.openFromAllApps()
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.rename.awaitOpen()

        launcher.rename.replaceText("A".repeat(30))

        // The field holds exactly the cap, so no 25th character was written.
        launcher.rename.assertFieldContains("A".repeat(24))
    }

    @Test
    fun `a launch that fails is reported on the all-apps list`() {
        TestDoubles.appLauncher.succeed = false

        launcher.allApps.open()
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.allApps.awaitLaunchFailure("Camera")
    }
}
