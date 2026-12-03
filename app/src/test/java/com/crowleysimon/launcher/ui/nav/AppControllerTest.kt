package com.crowleysimon.launcher.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppControllerTest {
    private val navigator = Navigator()
    private val controller = AppController(navigator)

    @Test
    fun `star on home opens settings`() {
        assertTrue(controller.handleKey(HardwareKey.Star))
        assertEquals(Screen.Settings, navigator.current)
    }

    @Test
    fun `pound on home opens all apps`() {
        assertTrue(controller.handleKey(HardwareKey.Pound))
        assertEquals(Screen.AllApps(), navigator.current)
    }

    @Test
    fun `hardware keys away from home are ignored`() {
        navigator.push(Screen.Settings)
        assertFalse(controller.handleKey(HardwareKey.Star))
        assertFalse(controller.handleKey(HardwareKey.Pound))
    }

    @Test
    fun `digit handler only fires when registered`() {
        assertFalse(controller.handleDigit(5))

        val seen = mutableListOf<Int>()
        controller.setDigitHandler(Any()) { digit ->
            seen += digit
            true
        }

        assertTrue(controller.handleDigit(5))
        assertEquals(listOf(5), seen)
    }

    @Test
    fun `clearing another owner's handlers does nothing`() {
        val owner = Any()
        controller.setDigitHandler(owner) { true }
        controller.clearDigitHandler(Any())
        assertTrue(controller.handleDigit(1))

        controller.setDpadHandler(owner) { _, _ -> true }
        controller.clearDpadHandler(Any())
        assertTrue(controller.handleDpad(23, true))
    }

    @Test
    fun `hardware shortcuts gate digits and dpad`() {
        controller.setDigitHandler(this) { true }
        controller.setDpadHandler(this) { _, _ -> true }
        controller.hardwareShortcutsEnabled = false
        assertFalse(controller.handleDigit(1))
        assertFalse(controller.handleDpad(23, true))
    }
}
