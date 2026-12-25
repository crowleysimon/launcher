package com.crowleysimon.launcher.ui.screens.slots

import com.crowleysimon.launcher.settings.Slots
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.robots.slots.SlotPickerRobot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The real [SlotPickerScreen] over the real view model: nine rows whose labels
 * come from the live pins.
 */
@RunWith(RobolectricTestRunner::class)
// Tall enough that all nine rows are composed, so an absent row is a real absence.
@Config(qualifiers = "w480dp-h1400dp")
class SlotPickerScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val picker = SlotPickerRobot()

    @Before
    fun setUp() {
        picker.setUp()
    }

    @After
    fun tearDown() {
        picker.tearDown()
    }

    @Test
    fun `all nine slots are listed, free ones read empty`() {
        picker.showPicker()

        picker.assertTitle()
        for (number in 1..9) {
            picker.assertEmptySlot(number)
        }
    }

    @Test
    fun `the current pins label their rows`() {
        picker.pin(0, CAMERA)
        picker.showPicker()

        // The header names the app too, so the numbered row is the exact target.
        picker.assertSlotLabel(1, "Camera")
        picker.assertNoEmptySlot(1)
        picker.assertEmptySlot(2)
    }

    @Test
    fun `a pin to an uninstalled app keeps the placeholder name out of the row`() {
        picker.pinOccupiedAndVanished()
        picker.showPicker()

        // The vanished pin has no label to show, so the row falls back to Empty.
        picker.assertSlotLabel(1, "Camera")
        picker.assertEmptySlot(2)
    }

    @Test
    fun `choosing a slot pins the app and shows it there`() {
        picker.showPicker()

        picker.clickEmptySlot(5)

        picker.awaitSlots { slots -> slots[4] == CAMERA }
        picker.waitForIdle()
        picker.assertSlotLabel(5, "Camera")
        // Assignment pops back to the all-apps list that sent us here.
        picker.assertReturnedToAllApps()
    }

    @Test
    fun `choosing a slot from assign mode exits to home`() {
        picker.showPicker(assignSlot = 8)

        picker.clickEmptySlot(5)

        picker.awaitSlots { slots -> slots[4] == CAMERA }
        picker.waitForIdle()
        picker.assertReturnedHome()
    }

    @Test
    fun `choosing a second slot moves the pin instead of duplicating it`() {
        picker.pin(0, CAMERA)
        picker.showPicker()

        picker.clickEmptySlot(7)

        picker.awaitSlots { slots -> slots[0] == null && slots[6] == CAMERA }
        picker.waitForIdle()
        picker.assertEmptySlot(1)
        picker.assertSlotLabel(7, "Camera")
    }

    @Test
    fun `the subtitle names the app being placed`() {
        picker.showPicker()

        // Every slot is free, so "Camera" can only be the header subtitle.
        picker.assertTextCount("Camera", 1, substring = true)
        picker.assertTextCount("Maps", 0, substring = true)
    }

    @Test
    fun `the hint bar stays hidden when only obvious actions exist`() {
        picker.showPicker()

        picker.assertTextAbsent("Select")
        picker.assertTextAbsent("Close")
    }

    @Test
    fun `the picker always offers exactly nine rows`() {
        picker.showPicker()

        assertEquals(Slots.COUNT, picker.slotCount())
        assertEquals("Camera", picker.appLabel())
    }

    private companion object {
        const val CAMERA = SlotPickerRobot.CAMERA
    }
}
