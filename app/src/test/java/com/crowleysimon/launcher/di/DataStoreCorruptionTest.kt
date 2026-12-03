package com.crowleysimon.launcher.di

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.notifications.DataStoreNotificationLog
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.notifications.NotificationLog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A corrupt DataStore file must be replaced with defaults, never thrown:
 * the log feeds HomeViewModel's startup combine, so a throw crash-loops a
 * default-home launcher.
 */
@RunWith(RobolectricTestRunner::class)
class DataStoreCorruptionTest {
    @Test
    fun `a corrupt log file decodes to an empty log and can be written again`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.filesDir.resolve("notification_log.preferences_pb").writeText("not a data store")
        val log: NotificationLog = DataStoreNotificationLog(
            DataStoreModule.notificationLogDataStore(context),
        )

        assertEquals(emptyList<FilteredNotification>(), log.entries.first())

        log.record(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        assertEquals(listOf("k"), log.entries.first().map { it.key })
    }

    @Test
    fun `a corrupt settings file falls back to defaults`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.filesDir.resolve("settings.preferences_pb").writeText("not a data store")

        val settings = DataStoreModule.settingsStore(context)

        assertEquals(emptySet<String>(), settings.hidden.first())
        assertEquals(List(9) { null }, settings.slots.first())
    }
}
