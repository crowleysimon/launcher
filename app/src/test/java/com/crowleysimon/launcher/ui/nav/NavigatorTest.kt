package com.crowleysimon.launcher.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigatorTest {
    @Test
    fun `push and pop walk the stack`() {
        val navigator = Navigator()
        assertEquals(Screen.Home, navigator.current)

        navigator.push(Screen.AllApps())
        assertEquals(Screen.AllApps(), navigator.current)
        assertTrue(navigator.canGoBack)

        assertTrue(navigator.pop())
        assertEquals(Screen.Home, navigator.current)
        assertFalse(navigator.canGoBack)
    }

    @Test
    fun `pop at the root is refused`() {
        val navigator = Navigator()
        assertFalse(navigator.pop())
        assertEquals(Screen.Home, navigator.current)
    }

    @Test
    fun `popUntil stops at the predicate`() {
        val navigator = Navigator()
        navigator.push(Screen.AllApps())
        navigator.push(Screen.Settings)

        navigator.popUntil { it is Screen.AllApps }

        assertEquals(Screen.AllApps(), navigator.current)
    }
}
