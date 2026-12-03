package com.crowleysimon.launcher.testing

import android.content.Context
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.apps.IconLoader
import com.crowleysimon.launcher.apps.PackageSource
import com.crowleysimon.launcher.di.BindingsModule
import com.crowleysimon.launcher.di.DataStoreModule
import com.crowleysimon.family.ui.prefs.FamilyPreferences
import com.crowleysimon.launcher.notifications.NotificationLog
import com.crowleysimon.launcher.settings.FamilyPreferencesSource
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.status.GlanceStatusRepository
import com.crowleysimon.launcher.ui.HomeRole
import com.crowleysimon.launcher.ui.NotificationAccess
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeGlanceStatusRepository(initial: String? = null) : GlanceStatusRepository {
    val flow = MutableStateFlow(initial)
    override val status: Flow<String?> = flow
}

class FakeFamilyPreferencesSource(initial: FamilyPreferences? = null) : FamilyPreferencesSource {
    val flow = MutableStateFlow(initial)
    override val preferences: Flow<FamilyPreferences?> = flow
}

/**
 * The instances Hilt flow tests drive. Robolectric keeps one classloader per
 * test class, so tests reset this in @After.
 */
object TestDoubles {
    var packageSource = FakePackageSource()
    var iconLoader: IconLoader = FakeIconLoader()
    var appLauncher = FakeAppLauncher()
    var homeRole = FakeHomeRole()
    var notificationLog = FakeNotificationLog()
    var notificationAccess = FakeNotificationAccess()
    var glanceStatus = FakeGlanceStatusRepository()
    var familyPreferences = FakeFamilyPreferencesSource()

    /**
     * Swaps the in-memory log for a real `DataStoreNotificationLog`. The
     * notification-listener harness needs the real write: "the post reached the
     * log" only means something if the log is the production one. Set it in an
     * instance initialiser — Dagger resolves the binding the first time anything
     * asks for it, which is when the compose rule launches the activity, and
     * that is before `@Before`.
     */
    var notificationLogOverride: NotificationLog? = null

    /**
     * Swaps the fake catalogue for the real `PackageManagerSource`, so a real
     * system broadcast has somewhere real to land. Read at the same moment as
     * [notificationLogOverride] - see there for why.
     */
    var packageSourceOverride: PackageSource? = null

    /**
     * Swaps one seam for its production implementation (see
     * `RealBindingsRules`). Read when the graph resolves the binding - which is
     * when the compose rule launches the activity, before `@Before` - so tests
     * set these through a rule ordered ahead of the Hilt rule.
     */
    var appLauncherOverride: AppLauncher? = null
    var homeRoleOverride: HomeRole? = null
    var notificationAccessOverride: NotificationAccess? = null
    var settingsStoreOverride: SettingsStore? = null
    var glanceStatusOverride: GlanceStatusRepository? = null
    var familyPreferencesOverride: FamilyPreferencesSource? = null

    fun reset() {
        packageSource = FakePackageSource()
        iconLoader = FakeIconLoader()
        appLauncher = FakeAppLauncher()
        homeRole = FakeHomeRole()
        notificationLog = FakeNotificationLog()
        notificationAccess = FakeNotificationAccess()
        glanceStatus = FakeGlanceStatusRepository()
        familyPreferences = FakeFamilyPreferencesSource()
        notificationLogOverride = null
        packageSourceOverride = null
        appLauncherOverride = null
        homeRoleOverride = null
        notificationAccessOverride = null
        settingsStoreOverride = null
        glanceStatusOverride = null
        familyPreferencesOverride = null
    }
}

/** Replaces every production seam with a test double. */
@TestInstallIn(components = [SingletonComponent::class], replaces = [BindingsModule::class])
@Module
object TestBindingsModule {
    @Provides
    @Singleton
    fun packageSource(): PackageSource =
        TestDoubles.packageSourceOverride ?: TestDoubles.packageSource

    @Provides
    @Singleton
    fun iconLoader(): IconLoader = TestDoubles.iconLoader

    @Provides
    @Singleton
    fun appLauncher(): AppLauncher = TestDoubles.appLauncherOverride ?: TestDoubles.appLauncher

    @Provides
    @Singleton
    fun homeRole(): HomeRole = TestDoubles.homeRoleOverride
        ?: FakeHomeRole(FakeHomeRole.initialHeld).also { TestDoubles.homeRole = it }

    @Provides
    @Singleton
    fun notificationLog(): NotificationLog =
        TestDoubles.notificationLogOverride ?: TestDoubles.notificationLog

    @Provides
    @Singleton
    fun notificationAccess(): NotificationAccess =
        TestDoubles.notificationAccessOverride ?: TestDoubles.notificationAccess

    @Provides
    @Singleton
    fun glanceStatusRepository(): GlanceStatusRepository =
        TestDoubles.glanceStatusOverride ?: TestDoubles.glanceStatus

    @Provides
    @Singleton
    fun familyPreferencesSource(): FamilyPreferencesSource =
        TestDoubles.familyPreferencesOverride ?: TestDoubles.familyPreferences
}

/** A unique throwaway settings file per graph. */
@TestInstallIn(components = [SingletonComponent::class], replaces = [DataStoreModule::class])
@Module
object TestSettingsModule {
    @Provides
    @Singleton
    fun settingsStore(@ApplicationContext context: Context): SettingsStore =
        TestDoubles.settingsStoreOverride
            ?: testSettingsStore(context, CoroutineScope(SupervisorJob() + Dispatchers.IO))
}
