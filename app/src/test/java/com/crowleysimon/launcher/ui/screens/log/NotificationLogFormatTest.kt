package com.crowleysimon.launcher.ui.screens.log

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationLogFormatTest {
    private val clock = Clock.fixed(Instant.parse("2026-09-22T14:32:00Z"), ZoneOffset.UTC)

    @Test
    fun `today shows the time`() {
        val postedAt = Instant.parse("2026-09-22T09:05:00Z").toEpochMilli()

        assertEquals("09:05", NotificationLogFormat.timestamp(postedAt, clock, Locale.ENGLISH))
    }

    @Test
    fun `older entries show the day`() {
        val postedAt = Instant.parse("2026-09-21T22:00:00Z").toEpochMilli()

        assertEquals("21 Sep", NotificationLogFormat.timestamp(postedAt, clock, Locale.ENGLISH))
    }
}
