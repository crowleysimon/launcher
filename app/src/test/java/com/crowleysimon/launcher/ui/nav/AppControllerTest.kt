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

    @Test
    fun `call invokes global handler on home and non-home screens`() {
        var calls = 0
        val callController = AppController(navigator) { calls++ }

        assertTrue(callController.handleKey(HardwareKey.Call))
        assertEquals(1, calls)

        navigator.push(Screen.Settings)
        assertTrue(callController.handleKey(HardwareKey.Call))
        assertEquals(2, calls)
    }

    @Test
    fun `screen key override for call takes precedence over global handler`() {
        var globalCalls = 0
        var overrideCalls = 0
        val callController = AppController(navigator) { globalCalls++ }
        callController.setKeyOverride(this) { key ->
            if (key == HardwareKey.Call) {
                overrideCalls++
                true
            } else {
                false
            }
        }

        assertTrue(callController.handleKey(HardwareKey.Call))
        assertEquals(1, overrideCalls)
        assertEquals(0, globalCalls)
    }

    @Test
    fun `hardware shortcuts gate global call handler`() {
        var calls = 0
        val callController = AppController(navigator) { calls++ }
        callController.hardwareShortcutsEnabled = false

        assertFalse(callController.handleKey(HardwareKey.Call))
        assertEquals(0, calls)
    }
}
