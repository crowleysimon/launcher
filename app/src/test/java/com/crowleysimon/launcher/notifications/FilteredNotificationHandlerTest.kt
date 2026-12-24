package com.crowleysimon.launcher.notifications

import android.app.PendingIntent
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.testing.testNotificationLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FilteredNotificationHandlerTest {
    private lateinit var scope: CoroutineScope
    private lateinit var log: NotificationLog
    private lateinit var openTargets: NotificationOpenTargets
    private lateinit var handler: FilteredNotificationHandler

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
        log = testNotificationLog(context, scope)
        openTargets = NotificationOpenTargets()
        handler = FilteredNotificationHandler("com.own", log, openTargets, scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun pending(): PendingIntent = PendingIntent.getActivity(
        ApplicationProvider.getApplicationContext(),
        0,
        Intent("com.a.chat.OPEN"),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun posted(
        key: String = "k",
        packageName: String = "com.a.chat",
        clearable: Boolean = true,
        text: String = "hello",
    ) = PostedNotification(
        key = key,
        packageName = packageName,
        title = "Ada",
        text = text,
        postedAt = 1L,
        isClearable = clearable,
        contentIntent = pending(),
    )

    private class Cancels {
        val keys = mutableListOf<String>()
        fun cancel(key: String) {
            keys += key
        }
    }

    @Test
    fun `a clearable post from a filtered app is cancelled, logged and openable`() = runTest {
        handler.setFiltered(setOf("com.a.chat"))
        val cancels = Cancels()

        assertTrue(handler.onPosted(posted(), cancels::cancel))

        assertEquals(listOf("k"), cancels.keys)
        assertEquals(listOf("k"), log.entries.first().map { it.key })
        assertNotNull(openTargets.get("k"))
    }

    @Test
    fun `an update replaces the log entry and is cancelled again`() = runTest {
        handler.setFiltered(setOf("com.a.chat"))
        val cancels = Cancels()

        handler.onPosted(posted(text = "old"), cancels::cancel)
        handler.onPosted(posted(text = "new"), cancels::cancel)

        assertEquals(listOf("k", "k"), cancels.keys)
        val entries = log.entries.first()
        assertEquals(1, entries.size)
        assertEquals("new", entries.single().text)
    }

    @Test
    fun `ongoing, unfiltered and own-package posts pass through`() = runTest {
        handler.setFiltered(setOf("com.a.chat"))
        val cancels = Cancels()

        assertFalse(handler.onPosted(posted(clearable = false), cancels::cancel))
        assertFalse(handler.onPosted(posted(packageName = "com.a.mail"), cancels::cancel))
        assertFalse(handler.onPosted(posted(packageName = "com.own"), cancels::cancel))

        assertTrue(cancels.keys.isEmpty())
        assertTrue(log.entries.first().isEmpty())
    }

    @Test
    fun `sweep cancels and records existing active notifications`() = runTest {
        handler.setFiltered(setOf("com.a.chat"))
        val cancels = Cancels()

        handler.sweep(
            activeNotifications = {
                listOf(
                    posted(key = "a"),
                    posted(key = "b", clearable = false),
                    posted(key = "c", packageName = "com.a.mail"),
                )
            },
            cancel = cancels::cancel,
        )

        assertEquals(listOf("a"), cancels.keys)
        assertEquals(listOf("a"), log.entries.first().map { it.key })
    }

    @Test
    fun `canFilter short-circuits unfiltered and non-clearable posts`() {
        handler.setFiltered(setOf("com.a.chat"))

        assertTrue(handler.canFilter("com.a.chat", isClearable = true))
        assertFalse(handler.canFilter("com.a.chat", isClearable = false))
        assertFalse(handler.canFilter("com.a.mail", isClearable = true))
        assertFalse(handler.canFilter("com.own", isClearable = true))
    }

    /** Records every write so coalescing and failure containment are observable. */
    private class RecordingLog(private val failFirst: Boolean = false) : NotificationLog {
        val recorded = mutableListOf<FilteredNotification>()
        private val _entries = MutableStateFlow<List<FilteredNotification>>(emptyList())
        override val entries: StateFlow<List<FilteredNotification>> = _entries.asStateFlow()
        private var failed = false

        override suspend fun record(notification: FilteredNotification) {
            if (failFirst && !failed) {
                failed = true
                throw RuntimeException("disk full")
            }
            recorded += notification
            _entries.value = NotificationLogRules.record(_entries.value, notification)
        }

        override suspend fun remove(key: String) {
            _entries.value = NotificationLogRules.remove(_entries.value, key)
        }

        override suspend fun clear() {
            _entries.value = emptyList()
        }
    }

    @Test
    fun `rapid updates for one key coalesce into one write`() = runTest {
        val recording = RecordingLog()
        val handler = FilteredNotificationHandler(
            "com.own",
            recording,
            NotificationOpenTargets(),
            CoroutineScope(StandardTestDispatcher(testScheduler)),
        )
        handler.setFiltered(setOf("com.a.chat"))
        val cancels = Cancels()

        handler.onPosted(posted(text = "one"), cancels::cancel)
        handler.onPosted(posted(text = "two"), cancels::cancel)
        handler.onPosted(posted(text = "three"), cancels::cancel)
        runCurrent()

        assertEquals(listOf("three"), recording.recorded.map { it.text })
    }

    @Test
    fun `a blocked writer bounds distinct-key entries bytes and drain work`() = runTest {
        val recordStarted = CompletableDeferred<Unit>()
        val releaseRecord = CompletableDeferred<Unit>()
        var writes = 0
        val blockingLog = object : NotificationLog {
            override val entries = MutableStateFlow<List<FilteredNotification>>(emptyList())
            override suspend fun record(notification: FilteredNotification) {
                writes++
                if (writes == 1) {
                    recordStarted.complete(Unit)
                    releaseRecord.await()
                }
            }
            override suspend fun remove(key: String) = Unit
            override suspend fun clear() = Unit
        }
        val handler = FilteredNotificationHandler(
            "com.own", blockingLog, NotificationOpenTargets(),
            CoroutineScope(StandardTestDispatcher(testScheduler)),
        )
        handler.setFiltered(setOf("com.a.chat"))
        runCurrent()
        var cancelled = 0

        repeat(FilteredNotificationHandler.MAX_PENDING_ENTRIES * 4) { index ->
            handler.onPosted(
                posted(key = "key-$index", text = "text-".repeat(200)),
            ) { cancelled++ }
        }
        runCurrent()
        assertTrue(recordStarted.isCompleted)
        assertTrue(handler.pendingCount <= FilteredNotificationHandler.MAX_PENDING_ENTRIES)
        assertTrue(handler.retainedBytes <= FilteredNotificationHandler.MAX_PENDING_BYTES)
        assertTrue(writes == 1) // one blocked writer, never one job per notification
        assertEquals(FilteredNotificationHandler.MAX_PENDING_ENTRIES * 4, cancelled)

        releaseRecord.complete(Unit)
        runCurrent()
        assertTrue(writes <= FilteredNotificationHandler.MAX_PENDING_ENTRIES + 1)
        assertEquals(0, handler.pendingCount)
        assertEquals(0, handler.retainedBytes)

        val latest = "\uD83D\uDE00".repeat(2_000) + " tail"
        repeat(FilteredNotificationHandler.MAX_PENDING_ENTRIES * 2) { index ->
            handler.onPosted(posted(key = "big-$index", text = latest)) { }
        }
        runCurrent()
        assertTrue(handler.pendingCount <= FilteredNotificationHandler.MAX_PENDING_ENTRIES)
        assertTrue(handler.retainedBytes <= FilteredNotificationHandler.MAX_PENDING_BYTES)
    }

    @Test
    fun `latest update replaces without consuming a second pending slot`() = runTest {
        val log = RecordingLog()
        val handler = FilteredNotificationHandler(
            "com.own", log, NotificationOpenTargets(),
            CoroutineScope(StandardTestDispatcher(testScheduler)),
        )
        handler.setFiltered(setOf("com.a.chat"))
        handler.onPosted(posted(key = "same", text = "old")) { }
        val bytes = handler.retainedBytes
        handler.onPosted(posted(key = "same", text = "new")) { }
        assertEquals(1, handler.pendingCount)
        assertEquals(bytes, handler.retainedBytes)
    }

    @Test
    fun `a log write failure is contained and later writes still land`() = runTest {
        val recording = RecordingLog(failFirst = true)
        val errors = mutableListOf<Throwable>()
        val handler = FilteredNotificationHandler(
            "com.own",
            recording,
            NotificationOpenTargets(),
            CoroutineScope(
                SupervisorJob() + StandardTestDispatcher(testScheduler) +
                    CoroutineExceptionHandler { _, error -> errors += error },
            ),
        )
        handler.setFiltered(setOf("com.a.chat"))
        val cancels = Cancels()

        handler.onPosted(posted(key = "a", text = "first"), cancels::cancel)
        runCurrent()
        handler.onPosted(posted(key = "b", text = "second"), cancels::cancel)
        runCurrent()

        assertTrue("uncaught: $errors", errors.isEmpty())
        assertEquals(listOf("second"), recording.recorded.map { it.text })
    }
}
