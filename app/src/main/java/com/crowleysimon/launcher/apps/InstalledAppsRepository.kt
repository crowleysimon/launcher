package com.crowleysimon.launcher.apps

import android.os.Process
import com.crowleysimon.launcher.di.ApplicationScope
import com.crowleysimon.launcher.di.IoDispatcher
import com.crowleysimon.launcher.settings.SettingsStore
import javax.inject.Inject
import javax.inject.Singleton
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Immutable result of the latest complete query, including explicitly error/no-cache. */
enum class CatalogueStatus { Loading, SuccessEmpty, SuccessNonEmpty, ErrorWithCache, ErrorNoCache }

data class CatalogueSnapshot(
    val status: CatalogueStatus = CatalogueStatus.Loading,
    val entries: List<AppEntry> = emptyList(),
    val generation: Long = 0,
)

/** Start/package/resume triggers conflate; outdated completions never publish status or entries. */
@Singleton
class InstalledAppsRepository @Inject constructor(
    private val source: PackageSource,
    private val settings: SettingsStore,
    @IoDispatcher private val io: CoroutineDispatcher,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val requestedGeneration = AtomicLong(0)
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val waiterLock = Any()
    private val waiters = mutableListOf<Pair<Long, CompletableDeferred<Unit>>>()
    private val _snapshot = MutableStateFlow(CatalogueSnapshot())
    val snapshot: StateFlow<CatalogueSnapshot> = _snapshot.asStateFlow()

    /** Presentation remains package-global; launch identity and pins remain profile-specific. */
    val entries: StateFlow<List<AppEntry>> =
        combine(_snapshot, settings.labels) { snap, labels ->
            snap.entries.map { entry ->
                labels[entry.packageName]?.let { entry.copy(label = it) } ?: entry
            }.let { AppSorter.sortedByLabel(it) }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val failed: StateFlow<Boolean> = _snapshot.map {
        it.status == CatalogueStatus.ErrorNoCache || it.status == CatalogueStatus.ErrorWithCache
    }.stateIn(scope, SharingStarted.Eagerly, false)
    val emptyCatalogue: StateFlow<Boolean> = _snapshot.map { it.status == CatalogueStatus.SuccessEmpty }
        .stateIn(scope, SharingStarted.Eagerly, false)

    suspend fun refresh() {
        val waiter = CompletableDeferred<Unit>()
        val generation = synchronized(waiterLock) {
            requestedGeneration.incrementAndGet().also { waiters += it to waiter }
        }
        if (requests.trySend(Unit).isFailure) {
            finishWaiters(generation)
            return
        }
        try {
            waiter.await()
        } finally {
            synchronized(waiterLock) { waiters.removeAll { it.second === waiter } }
        }
    }

    private fun requestRefresh() {
        synchronized(waiterLock) { requestedGeneration.incrementAndGet() }
        requests.trySend(Unit)
    }

    private suspend fun runQueries() {
        for (request in requests) {
            val requested = requestedGeneration.get()
            val result = runCatching { withContext(io) { source.query() } }
            synchronized(waiterLock) {
                if (requestedGeneration.get() == requested) {
                    val previous = _snapshot.value
                    _snapshot.value = result.fold(
                        onSuccess = { loaded ->
                            val generation = previous.generation + 1 // invalidates same-version icons
                            CatalogueSnapshot(
                                status = if (loaded.isEmpty()) CatalogueStatus.SuccessEmpty
                                else CatalogueStatus.SuccessNonEmpty,
                                entries = loaded.map { it.copy(iconRevision = generation) },
                                generation = generation,
                            )
                        },
                        onFailure = {
                            CatalogueSnapshot(
                                status = if (previous.entries.isEmpty()) CatalogueStatus.ErrorNoCache
                                else CatalogueStatus.ErrorWithCache,
                                entries = previous.entries,
                                generation = previous.generation,
                            )
                        },
                    )
                }
            }
            // Superseded callers share the coalesced attempt rather than accumulate another job.
            finishWaiters(requested)
        }
    }

    private fun finishWaiters(generation: Long) {
        synchronized(waiterLock) {
            waiters.removeAll { (requested, waiter) ->
                (requested <= generation).also { if (it) waiter.complete(Unit) }
            }
        }
    }

    /** Exact stable ID, or a deterministic current-user migration target for old package pins. */
    fun entry(reference: String): AppEntry? = resolve(entries.value, reference)

    companion object {
        /** Resolve stable IDs and neither double-hide nor arbitrarily select a work-profile pin. */
        fun resolve(entries: List<AppEntry>, reference: String): AppEntry? =
            entries.firstOrNull { it.stableId == reference }
                ?: entries.asSequence()
                    .filter { it.packageName == reference && !it.isShortcut }
                    .sortedWith(
                        compareByDescending<AppEntry> { it.key.user == Process.myUserHandle() }
                            .thenBy { it.key.profileSerial ?: Long.MAX_VALUE }
                            .thenBy { it.activityName },
                    ).firstOrNull()
    }

    init {
        scope.launch { runQueries() }
        scope.launch { refresh() }
        scope.launch { source.changes.collect { requestRefresh() } }
    }
}
