package com.crowleysimon.launcher.notifications

import kotlinx.coroutines.flow.Flow

/** The filtered-notification log the UI observes and the service writes. */
interface NotificationLog {
    val entries: Flow<List<FilteredNotification>>

    suspend fun record(notification: FilteredNotification)

    suspend fun remove(key: String)

    suspend fun clear()
}
