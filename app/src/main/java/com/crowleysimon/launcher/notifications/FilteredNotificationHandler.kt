package com.crowleysimon.launcher.notifications

import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Decides filtering and logs accepted posts without retaining an unbounded producer storm.
 *
 * Cancellation is immediate and independent of persistence. Writes have one drain worker,
 * latest-per-key coalescing, and two admission budgets. If either budget is full, the oldest
 * distinct pending keys are discarded so the newest useful diagnostic record survives.
 * Persisted history remains separately capped by [NotificationLogRules].
 */
class FilteredNotificationHandler(
    private val ownPackage: String,
    private val log: NotificationLog,
    private val openTargets: NotificationOpenTargets,
    private val scope: CoroutineScope,
) {
    @Volatile
    private var filtered: Set<String> = emptySet()

    private val pendingLock = Any()
    private val pending = LinkedHashMap<String, FilteredNotification>()
    private var pendingBytes = 0
    private var draining = false

    @VisibleForTesting
    internal val pendingCount: Int
        get() = synchronized(pendingLock) { pending.size }

    @VisibleForTesting
    internal val retainedBytes: Int
        get() = synchronized(pendingLock) { pendingBytes }

    fun setFiltered(packages: Set<String>) {
        filtered = packages
    }

    /** Cheap pre-check so the caller can skip snapshotting posts that will never filter. */
    fun canFilter(packageName: String, isClearable: Boolean): Boolean =
        NotificationFilterRules.shouldFilter(packageName, ownPackage, isClearable, filtered)

    /** Returns true when [cancel] was invoked for a filtered notification. */
    fun onPosted(posted: PostedNotification, cancel: (String) -> Unit): Boolean {
        if (!canFilter(posted.packageName, posted.isClearable)) return false
        cancel(posted.key)
        openTargets.put(posted.key, posted.contentIntent)
        enqueue(posted.toLogEntry())
        return true
    }

    /** Applies the filter to notifications that are already showing. */
    fun sweep(activeNotifications: () -> List<PostedNotification>, cancel: (String) -> Unit) {
        activeNotifications().forEach { onPosted(it, cancel) }
    }

    private fun enqueue(entry: FilteredNotification) {
        val bytes = entry.retainedBytes()
        val start = synchronized(pendingLock) {
            pending.remove(entry.key)?.let { pendingBytes -= it.retainedBytes() }
            while (
                pending.size >= MAX_PENDING_ENTRIES ||
                pendingBytes + bytes > MAX_PENDING_BYTES
            ) {
                val oldest = pending.entries.iterator()
                if (!oldest.hasNext()) break // One bounded-text entry always fits by itself.
                pendingBytes -= oldest.next().value.retainedBytes()
                oldest.remove()
            }
            if (bytes <= MAX_PENDING_BYTES) {
                pending[entry.key] = entry
                pendingBytes += bytes
            }
            if (draining) {
                false
            } else {
                draining = true
                true
            }
        }
        if (start) scope.launch { drain() }
    }

    private suspend fun drain() {
        while (true) {
            val next = synchronized(pendingLock) {
                val first = pending.entries.firstOrNull()
                if (first == null) {
                    draining = false
                    null
                } else {
                    pending.remove(first.key)
                    pendingBytes -= first.value.retainedBytes()
                    first.value
                }
            } ?: return
            // The hot cancellation/enqueue path doesn't wait. An IO failure drops only
            // this diagnostic write; coalesced pending writes still drain next.
            runCatching { log.record(next) }
        }
    }

    internal companion object {
        const val MAX_PENDING_ENTRIES = 128
        const val MAX_PENDING_BYTES = 256 * 1024

        /** Deterministic UTF-16 accounting plus bounded per-entry/key collection overhead. */
        private fun FilteredNotification.retainedBytes(): Int = 128 + 2 * (
            key.length + packageName.length + (title?.length ?: 0) + (text?.length ?: 0)
        )
    }
}
