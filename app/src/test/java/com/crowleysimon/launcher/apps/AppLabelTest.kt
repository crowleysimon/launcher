package com.crowleysimon.launcher.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLabelTest {
    @Test
    fun `fold strips accents and case`() {
        assertEquals("cafe", AppLabel.fold("Café"))
    }

    @Test
    fun `fold transliterates sharp s`() {
        assertEquals("strasse", AppLabel.fold("Straße"))
    }

    @Test
    fun `words split on non letters`() {
        assertEquals(listOf("google", "maps"), AppLabel.words("Google Maps"))
    }

    @Test
    fun `leading digits are separators, not words`() {
        assertEquals(listOf("password"), AppLabel.words("1Password"))
    }

    @Test
    fun `hyphens and symbols split words`() {
        assertEquals(listOf("f", "droid"), AppLabel.words("F-Droid"))
    }
}
