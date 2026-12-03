package com.crowleysimon.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SlotsTest {
    @Test
    fun `empty has nine empty slots`() {
        assertEquals(9, Slots.empty().size)
        assertEquals(List(9) { null }, Slots.empty())
    }

    @Test
    fun `assign places the app at the index`() {
        val result = Slots.assign(Slots.empty(), "com.a.phone", 0)
        assertEquals("com.a.phone", result[0])
        assertNull(result[1])
    }

    @Test
    fun `assign moves an app pinned elsewhere`() {
        val current = Slots.assign(Slots.empty(), "com.a.phone", 0)
        val result = Slots.assign(current, "com.a.phone", 4)
        assertNull(result[0])
        assertEquals("com.a.phone", result[4])
        assertEquals(1, result.count { it == "com.a.phone" })
    }

    @Test
    fun `assign replaces the occupant of the target slot`() {
        val current = Slots.assign(Slots.empty(), "com.a.old", 2)
        val result = Slots.assign(current, "com.a.new", 2)
        assertEquals("com.a.new", result[2])
        assertEquals(0, result.count { it == "com.a.old" })
    }

    @Test
    fun `clear empties only the slot`() {
        val current = Slots.assign(Slots.assign(Slots.empty(), "com.a.phone", 0), "com.a.maps", 8)
        val result = Slots.clear(current, 0)
        assertNull(result[0])
        assertEquals("com.a.maps", result[8])
    }

    @Test
    fun `slotOf finds the pin`() {
        val current = Slots.assign(Slots.empty(), "com.a.phone", 5)
        assertEquals(5, Slots.slotOf(current, "com.a.phone"))
        assertNull(Slots.slotOf(current, "com.a.missing"))
    }

    @Test
    fun `out of range indexes are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            Slots.assign(Slots.empty(), "com.a.phone", 9)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Slots.clear(Slots.empty(), -1)
        }
    }
}
