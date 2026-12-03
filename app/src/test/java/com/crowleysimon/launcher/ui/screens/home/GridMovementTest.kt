package com.crowleysimon.launcher.ui.screens.home

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GridMovementTest {
    @Test
    fun `down moves to the next row`() {
        assertEquals(7, GridMovement.move(4, KeyEvent.KEYCODE_DPAD_DOWN))
    }

    @Test
    fun `down on the last row wraps to the first`() {
        assertEquals(1, GridMovement.move(7, KeyEvent.KEYCODE_DPAD_DOWN))
    }

    @Test
    fun `up on the first row wraps to the last`() {
        assertEquals(7, GridMovement.move(1, KeyEvent.KEYCODE_DPAD_UP))
    }

    @Test
    fun `left on the first column wraps to the last`() {
        assertEquals(2, GridMovement.move(0, KeyEvent.KEYCODE_DPAD_LEFT))
    }

    @Test
    fun `right on the last column wraps to the first`() {
        assertEquals(3, GridMovement.move(5, KeyEvent.KEYCODE_DPAD_RIGHT))
    }

    @Test
    fun `other keys leave the index alone`() {
        assertEquals(4, GridMovement.move(4, KeyEvent.KEYCODE_DPAD_CENTER))
    }

    @Test
    fun `activate keys are centre and enter`() {
        assertTrue(GridMovement.isActivate(KeyEvent.KEYCODE_DPAD_CENTER))
        assertTrue(GridMovement.isActivate(KeyEvent.KEYCODE_ENTER))
        assertFalse(GridMovement.isActivate(KeyEvent.KEYCODE_DPAD_UP))
    }

    @Test
    fun `out of range indexes are clamped before moving`() {
        assertEquals(3, GridMovement.move(-1, KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(5, GridMovement.move(9, KeyEvent.KEYCODE_DPAD_UP))
    }
}
