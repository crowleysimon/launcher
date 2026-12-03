package com.crowleysimon.launcher.notifications

import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DataStoreNotificationLogTest {
    @get:Rule val temp = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var file: File
    private lateinit var log: NotificationLog

    @Before
    fun setUp() {
        scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
        file = File(temp.root, "log-${UUID.randomUUID()}.preferences_pb")
        log = DataStoreNotificationLog(
            androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = scope) { file },
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun entry(key: String, text: String = "hello") = FilteredNotification(
        key = key,
        packageName = "com.a.chat",
        title = "Ada",
        text = text,
        postedAt = 1L,
    )

    @Test
    fun `record, update and read back`() = runTest {
        log.record(entry("a", text = "old"))
        log.record(entry("b"))
        log.record(entry("a", text = "new"))

        val entries = log.entries.first()
        assertEquals(listOf("a", "b"), entries.map { it.key })
        assertEquals("new", entries.first().text)
    }

    @Test
    fun `remove and clear`() = runTest {
        log.record(entry("a"))
        log.record(entry("b"))

        log.remove("a")
        assertEquals(listOf("b"), log.entries.first().map { it.key })

        log.clear()
        assertEquals(emptyList<FilteredNotification>(), log.entries.first())
    }

    @Test
    fun `a fresh instance reads the persisted log`() = runTest {
        log.record(entry("a"))
        scope.cancel()

        val secondScope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
        val second = DataStoreNotificationLog(
            androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = secondScope) { file },
        )
        try {
            assertEquals(listOf("a"), second.entries.first().map { it.key })
        } finally {
            secondScope.cancel()
        }
    }
}
