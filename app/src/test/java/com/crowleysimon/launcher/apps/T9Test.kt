package com.crowleysimon.launcher.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class T9Test {
    @Test
    fun `digits for launcher`() {
        assertEquals("52862437", T9.digitsFor("launcher"))
    }

    @Test
    fun `pqrs shares the seven`() {
        assertEquals("77", T9.digitsFor("rs"))
    }

    @Test
    fun `empty word has no digits`() {
        assertEquals("", T9.digitsFor(""))
    }
}
