package com.crowleysimon.launcher.notifications

import android.app.Notification
import android.os.Bundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PostedNotificationBoundsTest {
    @Test
    fun `oversized extras are bounded before retention and serialized bounded`() {
        val notification = Notification().apply {
            extras = Bundle().apply {
                putCharSequence(Notification.EXTRA_TITLE, "t".repeat(20_000))
                putCharSequence(Notification.EXTRA_TEXT, "x".repeat(80_000))
            }
        }
        val posted = PostedNotification.from(
            "key", "com.chat", notification, postedAt = 1L, isClearable = true,
        )
        val entry = posted.toLogEntry()
        val encoded = NotificationLogCodec.encode(listOf(entry))
        assertEquals(PostedNotification.MAX_NOTIFICATION_TEXT_CHARS, entry.title?.length)
        assertEquals(PostedNotification.MAX_NOTIFICATION_TEXT_CHARS, entry.text?.length)
        assertEquals(entry, NotificationLogCodec.decode(encoded).single())
    }

    @Test
    fun `missing title stays absent so the log can fall back to the app identity`() {
        val posted = PostedNotification.from(
            key = "no-title",
            packageName = "com.example.chat",
            notification = Notification(),
            postedAt = 1L,
            isClearable = true,
        ).toLogEntry()

        assertNull(posted.title)
        assertEquals("no-title", posted.key)
    }
}
