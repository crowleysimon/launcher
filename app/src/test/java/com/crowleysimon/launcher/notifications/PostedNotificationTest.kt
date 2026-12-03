package com.crowleysimon.launcher.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PostedNotificationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun notification(
        title: CharSequence?,
        text: CharSequence?,
        bigText: CharSequence? = null,
    ): Notification {
        val builder = Notification.Builder(context, "test")
        title?.let(builder::setContentTitle)
        text?.let(builder::setContentText)
        if (bigText != null) {
            builder.extras.putCharSequence(Notification.EXTRA_BIG_TEXT, bigText)
        }
        return builder.build()
    }

    @Test
    fun `maps title and text with trimming`() {
        val posted = PostedNotification.from(
            key = "k",
            packageName = "com.a.chat",
            notification = notification(" Ada ", " Lunch? "),
            postedAt = 42L,
            isClearable = true,
        )

        assertEquals("Ada", posted.title)
        assertEquals("Lunch?", posted.text)
        assertEquals(42L, posted.postedAt)
        assertEquals("com.a.chat", posted.packageName)
        assertTrue(posted.isClearable)
    }

    @Test
    fun `falls back to big text and maps blanks to null`() {
        val posted = PostedNotification.from(
            key = "k",
            packageName = "com.a.chat",
            notification = notification(title = "  ", text = null, bigText = " Long body "),
            postedAt = 0L,
            isClearable = false,
        )

        assertNull(posted.title)
        assertEquals("Long body", posted.text)
    }

    @Test
    fun `keeps the content intent`() {
        val pending = PendingIntent.getActivity(
            context,
            0,
            Intent("com.a.chat.OPEN"),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val built = Notification.Builder(context, "test")
            .setContentIntent(pending)
            .build()

        val posted = PostedNotification.from("k", "com.a.chat", built, 0L, true)

        assertEquals(pending, posted.contentIntent)
    }
}
