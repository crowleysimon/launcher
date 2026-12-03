package com.crowleysimon.launcher.di

import com.crowleysimon.launcher.apps.AppIconSource
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.apps.IconLoader
import com.crowleysimon.launcher.apps.IntentAppLauncher
import com.crowleysimon.launcher.apps.PackageIconLoader
import com.crowleysimon.launcher.apps.PackageManagerIconSource
import com.crowleysimon.launcher.apps.PackageManagerSource
import com.crowleysimon.launcher.apps.PackageSource
import com.crowleysimon.launcher.notifications.DataStoreNotificationLog
import com.crowleysimon.launcher.notifications.NotificationLog
import com.crowleysimon.launcher.settings.AndroidFamilyPreferencesSource
import com.crowleysimon.launcher.settings.FamilyPreferencesSource
import com.crowleysimon.launcher.status.ContentProviderGlanceStatusRepository
import com.crowleysimon.launcher.status.GlanceStatusRepository
import com.crowleysimon.launcher.ui.AndroidHomeRole
import com.crowleysimon.launcher.ui.AndroidNotificationAccess
import com.crowleysimon.launcher.ui.HomeRole
import com.crowleysimon.launcher.ui.NotificationAccess
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Seam bindings; Hilt flow tests replace this whole module with fakes. */
@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds
    @Singleton
    abstract fun packageSource(impl: PackageManagerSource): PackageSource

    @Binds
    @Singleton
    abstract fun iconLoader(impl: PackageIconLoader): IconLoader

    @Binds
    @Singleton
    abstract fun appIconSource(impl: PackageManagerIconSource): AppIconSource

    @Binds
    @Singleton
    abstract fun appLauncher(impl: IntentAppLauncher): AppLauncher

    @Binds
    @Singleton
    abstract fun homeRole(impl: AndroidHomeRole): HomeRole

    @Binds
    @Singleton
    abstract fun notificationLog(impl: DataStoreNotificationLog): NotificationLog

    @Binds
    @Singleton
    abstract fun notificationAccess(impl: AndroidNotificationAccess): NotificationAccess

    @Binds
    @Singleton
    abstract fun glanceStatusRepository(
        impl: ContentProviderGlanceStatusRepository,
    ): GlanceStatusRepository

    @Binds
    @Singleton
    abstract fun familyPreferencesSource(
        impl: AndroidFamilyPreferencesSource,
    ): FamilyPreferencesSource
}
