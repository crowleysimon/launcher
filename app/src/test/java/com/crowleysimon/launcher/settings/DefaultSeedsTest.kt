package com.crowleysimon.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultSeedsTest {
    private val phone = "com.android.dialer"
    private val messages = "com.android.messaging"
    private val settings = "com.android.settings"

    @Test
    fun `fills empty slots in candidate priority order`() {
        val result = DefaultSeeds.fill(
            current = Slots.empty(),
            installed = setOf(messages, phone, settings),
        )

        assertEquals(phone, result[0])
        assertEquals(messages, result[1])
        assertEquals(settings, result[2])
        assertNull(result[3])
    }

    @Test
    fun `keeps existing pins and fills around them`() {
        val current = Slots.assign(Slots.empty(), "com.user.custom", 0)

        val result = DefaultSeeds.fill(current, installed = setOf(phone, messages))

        assertEquals("com.user.custom", result[0])
        assertEquals(phone, result[1])
        assertEquals(messages, result[2])
    }

    @Test
    fun `skips a candidate already pinned and picks the next`() {
        val current = Slots.assign(Slots.empty(), phone, 3)

        val result = DefaultSeeds.fill(current, installed = setOf(phone, messages))

        assertEquals(phone, result[3])
        assertEquals(messages, result[0])
        assertEquals(1, result.count { it == phone })
    }

    @Test
    fun `missing candidates leave holes`() {
        val result = DefaultSeeds.fill(Slots.empty(), installed = setOf(settings))
        assertEquals(settings, result[0])
        assertNull(result[1])
    }

    @Test
    fun `uses the first installed variant of a candidate`() {
        val googleDialer = "com.google.android.dialer"
        val result = DefaultSeeds.fill(
            Slots.empty(),
            installed = setOf(phone, googleDialer),
        )
        assertEquals(phone, result[0])
        assertEquals(0, result.count { it == googleDialer })
    }

    @Test
    fun `never fills more than nine slots`() {
        val all = DefaultSeeds.CANDIDATES.flatten().toSet()
        val result = DefaultSeeds.fill(Slots.empty(), installed = all)
        assertEquals(9, result.size)
        assertEquals(9, result.count { it != null })
    }
}
