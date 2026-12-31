package com.crowleysimon.launcher.status

import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import com.crowleysimon.family.ui.status.FamilyStatusContract
import com.crowleysimon.launcher.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A coherent, immutable snapshot of the three explicitly read-only providers. */
interface GlanceStatusRepository {
    val status: Flow<String?>
}

object EmptyGlanceStatusRepository : GlanceStatusRepository {
    override val status: Flow<String?> = flowOf(null)
}

@Singleton
class ContentProviderGlanceStatusRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : GlanceStatusRepository {
    internal var snapshotReader: suspend () -> GlanceStatusSnapshot = {
        withContext(ioDispatcher) { readSnapshot() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val status: Flow<String?> = observeSnapshots()
        // Reading all fields before emission avoids mixing provider generations mid-tick.
        .transformLatest { snapshot ->
            val clockStatus = snapshot.clock
            val isTimerWithTarget = clockStatus != null &&
                clockStatus.kind.equals(FamilyStatusContract.Clock.KIND_TIMER, ignoreCase = true) &&
                clockStatus.targetEpochMs != null
            if (!isTimerWithTarget) {
                emit(GlanceStatusFormatter.format(snapshot, clock.millis()))
            } else {
                val targetMs = clockStatus.targetEpochMs
                while (true) {
                    val now = clock.millis()
                    emit(GlanceStatusFormatter.format(snapshot, now))
                    val remaining = targetMs - now
                    if (remaining <= 0L) break
                    delay(minOf(remaining, TIMER_TICK_MILLIS))
                }
            }
        }
        .distinctUntilChanged()

    internal fun readSnapshot(): GlanceStatusSnapshot = GlanceStatusSnapshot(
        weather = readWeather(),
        clock = readClock(),
        notes = readNotes(),
    )

    /** One reader, conflated requests, and latest-start-wins publication. */
    private fun observeSnapshots(): Flow<GlanceStatusSnapshot> = callbackFlow {
        val generation = AtomicLong(0)
        val requests = Channel<Long>(Channel.CONFLATED)
        val worker = launch {
            for (request in requests) {
                val result = runCatching { snapshotReader() }.getOrNull()
                if (result != null && request == generation.get()) trySend(result)
            }
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                requests.trySend(generation.incrementAndGet())
            }
        }
        val uris = listOf(
            FamilyStatusContract.Weather.CONTENT_URI,
            FamilyStatusContract.Clock.CONTENT_URI,
            FamilyStatusContract.Notes.CONTENT_URI,
        )
        uris.forEach { uri ->
            runCatching { resolver.registerContentObserver(uri, true, observer) }
        }
        requests.trySend(generation.get())
        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            runCatching { resolver.unregisterContentObserver(observer) }
            requests.close()
            worker.cancel()
        }
    }

    private val resolver get() = context.contentResolver

    private fun readWeather(): WeatherStatus? = runCatching {
        resolver.query(
            FamilyStatusContract.Weather.CONTENT_URI,
            FamilyStatusContract.Weather.PROJECTION, null, null, null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            WeatherStatus(
                text = cursor.stringOrNull(FamilyStatusContract.COL_TEXT),
                tempLabel = cursor.stringOrNull(FamilyStatusContract.Weather.COL_TEMP_LABEL),
                nextRainLabel = cursor.stringOrNull(FamilyStatusContract.Weather.COL_NEXT_RAIN_LABEL),
                updatedAtMs = cursor.longOrNull(FamilyStatusContract.Weather.COL_UPDATED_AT_MS),
            )
        }
    }.getOrNull()

    private fun readClock(): ClockStatus? = runCatching {
        resolver.query(
            FamilyStatusContract.Clock.CONTENT_URI,
            FamilyStatusContract.Clock.PROJECTION, null, null, null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            ClockStatus(
                text = cursor.stringOrNull(FamilyStatusContract.COL_TEXT),
                kind = cursor.stringOrNull(FamilyStatusContract.Clock.COL_KIND),
                targetEpochMs = cursor.longOrNull(FamilyStatusContract.Clock.COL_TARGET_EPOCH_MS),
                label = cursor.stringOrNull(FamilyStatusContract.Clock.COL_LABEL),
            )
        }
    }.getOrNull()

    private fun readNotes(): NotesStatus? = runCatching {
        resolver.query(
            FamilyStatusContract.Notes.CONTENT_URI,
            FamilyStatusContract.Notes.PROJECTION, null, null, null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            NotesStatus(
                text = cursor.stringOrNull(FamilyStatusContract.COL_TEXT),
                dueEpochMs = cursor.longOrNull(FamilyStatusContract.Notes.COL_DUE_EPOCH_MS),
                title = cursor.stringOrNull(FamilyStatusContract.Notes.COL_TITLE),
            )
        }
    }.getOrNull()

    private fun Cursor.stringOrNull(columnName: String): String? {
        val index = getColumnIndex(columnName)
        return if (index < 0 || isNull(index)) null else getString(index)
    }

    private fun Cursor.longOrNull(columnName: String): Long? {
        val index = getColumnIndex(columnName)
        return if (index < 0 || isNull(index)) null else getLong(index)
    }

    companion object {
        private const val TIMER_TICK_MILLIS = 1_000L
    }
}
