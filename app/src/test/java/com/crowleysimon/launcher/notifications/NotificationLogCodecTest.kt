package com.crowleysimon.launcher.notifications

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationLogCodecTest {
    @Test
    fun `round-trips entries including nulls`() {
        val entries = listOf(
            FilteredNotification("k1", "com.a.chat", "Ada", "Lunch?", 100L),
            FilteredNotification("k2", "com.a.mail", null, null, 200L),
        )

        assertEquals(entries, NotificationLogCodec.decode(NotificationLogCodec.encode(entries)))
    }

    @Test
    fun `decodes absent and malformed raw to empty`() {
        assertEquals(emptyList<FilteredNotification>(), NotificationLogCodec.decode(null))
        assertEquals(emptyList<FilteredNotification>(), NotificationLogCodec.decode(""))
        assertEquals(emptyList<FilteredNotification>(), NotificationLogCodec.decode("not json"))
        assertEquals(emptyList<FilteredNotification>(), NotificationLogCodec.decode("[{\"key\":1}]"))
    }
}
