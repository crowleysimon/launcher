package com.crowleysimon.launcher.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFilterRulesTest {
    private val filtered = setOf("com.a.chat")

    @Test
    fun `a clearable notification from a filtered app is filtered`() {
        assertTrue(
            NotificationFilterRules.shouldFilter("com.a.chat", "com.own", true, filtered),
        )
    }

    @Test
    fun `ongoing notifications are never filtered`() {
        assertFalse(
            NotificationFilterRules.shouldFilter("com.a.chat", "com.own", false, filtered),
        )
    }

    @Test
    fun `unfiltered and own packages are never filtered`() {
        assertFalse(NotificationFilterRules.shouldFilter("com.a.mail", "com.own", true, filtered))
        assertFalse(NotificationFilterRules.shouldFilter("com.own", "com.own", true, setOf("com.own")))
    }
}
