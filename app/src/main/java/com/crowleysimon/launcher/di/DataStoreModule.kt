package com.crowleysimon.launcher.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.crowleysimon.launcher.settings.SettingsStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class NotificationLogDataStore

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    /**
     * A corrupt file is replaced with defaults instead of thrown: the log feeds
     * HomeViewModel's startup combine, so a throw would crash-loop Home.
     */
    private fun preferencesCorruptionHandler(): ReplaceFileCorruptionHandler<Preferences> =
        ReplaceFileCorruptionHandler { emptyPreferences() }

    @Provides
    @Singleton
    fun settingsStore(@ApplicationContext context: Context): SettingsStore =
        settingsStore(context, context.filesDir.resolve(SETTINGS_FILE))

    /**
     * The same provider with the file chosen by the caller. Production always
     * uses [SETTINGS_FILE]; the corruption-startup test points it at a corrupt
     * throwaway file so the real handler is the code under test.
     */
    fun settingsStore(context: Context, file: File): SettingsStore {
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            corruptionHandler = preferencesCorruptionHandler(),
        ) {
            file
        }
        return SettingsStore(dataStore)
    }

    /** The filtered-notification log, kept in its own file for backup exclusion. */
    @Provides
    @Singleton
    @NotificationLogDataStore
    fun notificationLogDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        notificationLogDataStore(context, context.filesDir.resolve(LOG_FILE))

    /** The log's provider with the file chosen by the caller (see [settingsStore]). */
    fun notificationLogDataStore(context: Context, file: File): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            corruptionHandler = preferencesCorruptionHandler(),
        ) {
            file
        }

    const val SETTINGS_FILE = "settings.preferences_pb"
    const val LOG_FILE = "notification_log.preferences_pb"
}
