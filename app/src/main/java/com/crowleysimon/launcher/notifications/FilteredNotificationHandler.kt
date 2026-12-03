package com.crowleysimon.launcher.notifications

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The whole filter behaviour, independent of the Android service: decide,
 * cancel immediately, remember how to open it, and log the write asynchronously.
 *
 * Writes are coalesced per notification key and drained by a single worker, so
 * a storm cannot queue unbounded coroutines, the last update for a key wins, and
 * an IO failure never escapes the handler.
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
    private var draining = false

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
        val start = synchronized(pendingLock) {
            pending.remove(entry.key)
            pending[entry.key] = entry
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
                    first.value
                }
            } ?: return
            runCatching { log.record(next) }
        }
    }
}
