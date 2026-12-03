package com.crowleysimon.launcher.notifications

import android.app.PendingIntent
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationOpenTargetsTest {
    private fun intent(): PendingIntent = PendingIntent.getActivity(
        ApplicationProvider.getApplicationContext(),
        0,
        Intent("com.a.chat.OPEN"),
        PendingIntent.FLAG_IMMUTABLE,
    )

    @Test
    fun `put, get and remove by key`() {
        val targets = NotificationOpenTargets()
        val pending = intent()

        targets.put("k", pending)
        assertEquals(pending, targets.get("k"))

        targets.remove("k")
        assertNull(targets.get("k"))
    }

    @Test
    fun `null intents are ignored and the map evicts oldest`() {
        val targets = NotificationOpenTargets()
        targets.put("null", null)

        repeat(NotificationOpenTargets.CAP + 1) { index ->
            targets.put("k$index", intent())
        }

        assertNull(targets.get("k0"))
        assertEquals(NotificationOpenTargets.CAP, targets.sizeForTest())
    }
}
