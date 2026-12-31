package com.crowleysimon.launcher.status

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.family.ui.status.FamilyStatusContract
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ContentProviderGlanceStatusRepositoryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val fixedClock = Clock.fixed(Instant.ofEpochMilli(10_000L), ZoneOffset.UTC)

    @Before
    fun setUp() {
        FakeWeatherProvider.row = null
        FakeClockProvider.row = null
        FakeNotesProvider.row = null
    }

    @After
    fun tearDown() {
        FakeWeatherProvider.row = null
        FakeClockProvider.row = null
        FakeNotesProvider.row = null
    }

    @Test
    fun `returns null when no status providers are installed`() = runBlocking {
        val repo = ContentProviderGlanceStatusRepository(context, fixedClock, UnconfinedTestDispatcher())
        assertNull(repo.status.first())
    }

    @Test
    fun `joins available segments when only a subset of providers are installed`() = runBlocking {
        Robolectric.buildContentProvider(FakeWeatherProvider::class.java)
            .create(FamilyStatusContract.Weather.AUTHORITY)
        Robolectric.buildContentProvider(FakeNotesProvider::class.java)
            .create(FamilyStatusContract.Notes.AUTHORITY)

        FakeWeatherProvider.row = arrayOf("19°", "19°", null, 9_000L)
        FakeNotesProvider.row = arrayOf("Buy milk", 20_000L, "Buy milk")

        val repo = ContentProviderGlanceStatusRepository(context, fixedClock, UnconfinedTestDispatcher())
        assertEquals("19° · Buy milk", repo.status.first())
    }

    @Test
    fun `joins all three providers in order`() = runBlocking {
        Robolectric.buildContentProvider(FakeWeatherProvider::class.java)
            .create(FamilyStatusContract.Weather.AUTHORITY)
        Robolectric.buildContentProvider(FakeClockProvider::class.java)
            .create(FamilyStatusContract.Clock.AUTHORITY)
        Robolectric.buildContentProvider(FakeNotesProvider::class.java)
            .create(FamilyStatusContract.Notes.AUTHORITY)

        FakeWeatherProvider.row = arrayOf("18° · Rain 15:00", "18°", "Rain 15:00", 9_000L)
        FakeClockProvider.row = arrayOf(
            "Timer 04:30",
            FamilyStatusContract.Clock.KIND_TIMER,
            10_000L + 270_000L,
            "Timer",
        )
        FakeNotesProvider.row = arrayOf("Call vet 14:00", 30_000L, "Call vet")

        val repo = ContentProviderGlanceStatusRepository(context, fixedClock, UnconfinedTestDispatcher())
        assertEquals("18° · Rain 15:00 · Timer 04:30 · Call vet 14:00", repo.status.first())
    }

    @Test
    fun `updates live when a provider notifies ContentObserver`() = runBlocking {
        Robolectric.buildContentProvider(FakeWeatherProvider::class.java)
            .create(FamilyStatusContract.Weather.AUTHORITY)
        FakeWeatherProvider.row = arrayOf("18°", "18°", null, 9_000L)

        val repo = ContentProviderGlanceStatusRepository(context, fixedClock, UnconfinedTestDispatcher())
        val emissions = mutableListOf<String?>()
        val job = launch(Dispatchers.Unconfined) {
            repo.status.collect { emissions += it }
        }

        assertEquals(listOf<String?>("18°"), emissions)

        FakeWeatherProvider.row = arrayOf("22° · Clear", "22°", null, 11_000L)
        context.contentResolver.notifyChange(FamilyStatusContract.Weather.CONTENT_URI, null)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf<String?>("18°", "22° · Clear"), emissions)
        job.cancel()
    }

    @Test
    fun `stale providers cannot overwrite new snapshot while change storms keep one reader`() = runBlocking {
        val repo = ContentProviderGlanceStatusRepository(context, fixedClock, UnconfinedTestDispatcher())
        val firstRead = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val reads = AtomicInteger()
        val inFlight = AtomicInteger()
        repo.snapshotReader = {
            inFlight.incrementAndGet()
            try {
                val current = reads.incrementAndGet()
                if (current == 1) {
                    firstRead.complete(Unit)
                    releaseFirst.await()
                    GlanceStatusSnapshot(weather = WeatherStatus(text = "old"))
                } else {
                    GlanceStatusSnapshot(weather = WeatherStatus(text = "new"))
                }
            } finally {
                inFlight.decrementAndGet()
            }
        }
        val emissions = mutableListOf<String?>()
        val job = launch(Dispatchers.Unconfined) { repo.status.collect { emissions += it } }
        firstRead.await()
        repeat(100) { context.contentResolver.notifyChange(FamilyStatusContract.Notes.CONTENT_URI, null) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, reads.get()) // conflation: one pending request, never a queue of reads/jobs
        releaseFirst.complete(Unit)
        assertEquals(listOf("new"), emissions)
        assertEquals(2, reads.get())
        assertEquals(0, inFlight.get())
        job.cancel()
    }

    abstract class BaseFakeProvider(private val projection: Array<String>) : ContentProvider() {
        protected abstract fun currentRow(): Array<Any?>?
        override fun onCreate(): Boolean = true
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor = MatrixCursor(this.projection).apply {
            currentRow()?.let { addRow(it) }
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    class FakeWeatherProvider : BaseFakeProvider(FamilyStatusContract.Weather.PROJECTION) {
        override fun currentRow(): Array<Any?>? = row
        companion object {
            var row: Array<Any?>? = null
        }
    }

    class FakeClockProvider : BaseFakeProvider(FamilyStatusContract.Clock.PROJECTION) {
        override fun currentRow(): Array<Any?>? = row
        companion object {
            var row: Array<Any?>? = null
        }
    }

    class FakeNotesProvider : BaseFakeProvider(FamilyStatusContract.Notes.PROJECTION) {
        override fun currentRow(): Array<Any?>? = row
        companion object {
            var row: Array<Any?>? = null
        }
    }
}
