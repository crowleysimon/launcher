package com.crowleysimon.launcher.notifications

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.crowleysimon.launcher.di.NotificationLogDataStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The log lives in its own DataStore file so backup rules can exclude it. */
@Singleton
class DataStoreNotificationLog @Inject constructor(
    @NotificationLogDataStore private val dataStore: DataStore<Preferences>,
) : NotificationLog {
    override val entries: Flow<List<FilteredNotification>> =
        dataStore.data.map { stored -> NotificationLogCodec.decode(stored[LOG_KEY]) }

    override suspend fun record(notification: FilteredNotification) {
        dataStore.edit { stored ->
            stored[LOG_KEY] = NotificationLogCodec.encode(
                NotificationLogRules.record(NotificationLogCodec.decode(stored[LOG_KEY]), notification),
            )
        }
    }

    override suspend fun remove(key: String) {
        dataStore.edit { stored ->
            stored[LOG_KEY] = NotificationLogCodec.encode(
                NotificationLogRules.remove(NotificationLogCodec.decode(stored[LOG_KEY]), key),
            )
        }
    }

    override suspend fun clear() {
        dataStore.edit { stored -> stored.remove(LOG_KEY) }
    }

    companion object {
        val LOG_KEY = stringPreferencesKey("filtered_notifications")
    }
}
