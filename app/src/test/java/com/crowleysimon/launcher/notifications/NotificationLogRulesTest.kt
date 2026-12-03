package com.crowleysimon.launcher.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationLogRulesTest {
    private fun entry(key: String, text: String = "hello", postedAt: Long = 1L) = FilteredNotification(
        key = key,
        packageName = "com.a.chat",
        title = "Title",
        text = text,
        postedAt = postedAt,
    )

    @Test
    fun `record prepends the newest`() {
        val log = listOf(entry("a"), entry("b"))

        val result = NotificationLogRules.record(log, entry("c"))

        assertEquals(listOf("c", "a", "b"), result.map { it.key })
    }

    @Test
    fun `record replaces an existing key in place`() {
        val log = listOf(entry("a", text = "old"), entry("b"))

        val result = NotificationLogRules.record(log, entry("a", text = "new"))

        assertEquals(2, result.size)
        assertEquals(listOf("a", "b"), result.map { it.key })
        assertEquals("new", result.first().text)
    }

    @Test
    fun `record caps at fifty, dropping the oldest`() {
        val log = (1..50).map { entry("k$it") }

        val result = NotificationLogRules.record(log, entry("newest"))

        assertEquals(NotificationLogRules.CAP, result.size)
        assertEquals("newest", result.first().key)
        assertEquals("k49", result.last().key)
        assertEquals(false, result.any { it.key == "k50" })
    }

    @Test
    fun `remove drops only the matching key`() {
        val log = listOf(entry("a"), entry("b"))

        assertEquals(listOf("b"), NotificationLogRules.remove(log, "a").map { it.key })
    }
}
