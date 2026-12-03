package com.crowleysimon.launcher.testing

import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.notifications.NotificationLog
import com.crowleysimon.launcher.notifications.NotificationLogRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-memory log for screen tests and Hilt graphs. */
class FakeNotificationLog : NotificationLog {
    private val _entries = MutableStateFlow<List<FilteredNotification>>(emptyList())
    override val entries: StateFlow<List<FilteredNotification>> = _entries.asStateFlow()

    /** When set, the next write throws once and clears the flag (failure injection). */
    var failNextWrite = false

    private fun failIfArmed() {
        if (failNextWrite) {
            failNextWrite = false
            error("injected write failure")
        }
    }

    override suspend fun record(notification: FilteredNotification) {
        failIfArmed()
        _entries.value = NotificationLogRules.record(_entries.value, notification)
    }

    override suspend fun remove(key: String) {
        failIfArmed()
        _entries.value = NotificationLogRules.remove(_entries.value, key)
    }

    override suspend fun clear() {
        failIfArmed()
        _entries.value = emptyList()
    }

    fun seed(vararg entries: FilteredNotification) {
        _entries.value = entries.toList()
    }
}
