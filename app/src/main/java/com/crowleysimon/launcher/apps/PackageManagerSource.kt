package com.crowleysimon.launcher.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.pm.ShortcutInfo
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import com.crowleysimon.launcher.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.merge

/**
 * Every activity in every enabled profile, plus bounded static/dynamic/pinned shortcuts.
 * Pins are profile/component-specific. Labels and notification filters are package-global.
 * Old package-only pins resolve to the current profile and migrate in Home.
 */
@Singleton
class PackageManagerSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : PackageSource {
    private val packageManager = context.packageManager
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val systemGateway = systemProfileApps(context)
    private var gatewayOverride: ProfileAppsGateway? = null
    private var forceLegacy = false
    private val gateway get() = gatewayOverride ?: systemGateway
    private val callbacks = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = changed()
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = changed()
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = changed()
        override fun onPackagesAvailable(
            packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean,
        ) = changed()
        override fun onPackagesUnavailable(
            packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean,
        ) = changed()
        override fun onShortcutsChanged(
            packageName: String, shortcuts: MutableList<ShortcutInfo>, user: UserHandle,
        ) = changed()
    }

    /** Compatibility constructor for the minimally mocked PackageManager Robolectric tests. */
    internal constructor(context: Context, @IoDispatcher io: CoroutineDispatcher) : this(context) {
        forceLegacy = true
    }

    internal constructor(context: Context, gateway: ProfileAppsGateway) : this(context) {
        gatewayOverride = gateway
    }

    override val changes: Flow<Unit> = merge(PackageChangeMonitor.events, callbacks.asSharedFlow())

    init {
        runCatching { launcherApps?.registerCallback(callback, Handler(Looper.getMainLooper())) }
    }

    override suspend fun query(): List<AppEntry> {
        if (forceLegacy || !gateway.available) return queryLegacy()
        return gateway.profiles().filter(gateway::isProfileEnabled).flatMap(::queryProfile).sortedWith(
            compareBy<AppEntry, Long?>(nullsLast()) { it.key.profileSerial }
                .thenBy(AppEntry::packageName)
                .thenBy(AppEntry::activityName)
                .thenBy { it.key.shortcutId.orEmpty() },
        )
    }

    private fun queryProfile(user: UserHandle): List<AppEntry> {
        val serial = gateway.profileSerial(user) ?: return emptyList()
        val activities = gateway.activities(user)
        val activityEntries = activities.map { activity ->
            entry(serial, user, activity.component.packageName, activity.component.className,
                activity.label, activity.isSystem)
        }.ifEmpty { if (user == Process.myUserHandle()) queryLegacy() else emptyList() }
        val packages = activities.map { it.component.packageName }.distinct().sorted()
        val shortcuts = packages.flatMap { packageName ->
            queryShortcuts(
                packageName,
                activities.filter { it.component.packageName == packageName },
                serial, user,
            )
        }.take(MAX_SHORTCUTS_PER_PROFILE)
        return activityEntries + shortcuts
    }

    private fun queryShortcuts(
        packageName: String,
        activities: List<ProfileActivity>,
        serial: Long,
        user: UserHandle,
    ): List<AppEntry> = gateway.shortcuts(packageName, user).asSequence()
        .filter(ProfileShortcut::enabled)
        .sortedWith(compareBy<ProfileShortcut> {
            when {
                it.declaredInManifest -> 0
                it.dynamic -> 1
                else -> 2
            }
        }.thenBy(ProfileShortcut::rank).thenBy(ProfileShortcut::id))
        .take(MAX_SHORTCUTS_PER_PACKAGE)
        .mapNotNull { shortcut ->
            val activityName = shortcut.activityName
                ?: activities.firstOrNull()?.component?.className ?: return@mapNotNull null
            entry(serial, user, packageName, activityName,
                shortcut.label.trim().ifBlank { activities.firstOrNull()?.label ?: packageName },
                activities.firstOrNull()?.isSystem == true, shortcut.id, shortcut.lastChanged)
        }.toList()

    private fun entry(
        serial: Long, user: UserHandle, packageName: String, activityName: String,
        label: String, system: Boolean, shortcutId: String? = null, lastUpdated: Long = 0,
    ): AppEntry {
        val info = runCatching {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        }.getOrNull()
        return AppEntry(
            packageName = packageName, activityName = activityName, label = label.take(MAX_LABEL_LENGTH),
            versionCode = info?.longVersionCode ?: 0, isSystem = system,
            key = AppKey(serial, packageName, activityName, shortcutId, user),
            lastUpdateTime = maxOf(lastUpdated, info?.lastUpdateTime ?: 0),
        )
    }

    /** ResolveInfo.loadLabel and every matching component are retained in the compatibility path. */
    private fun queryLegacy(): List<AppEntry> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            .mapNotNull { toLegacyEntry(packageManager, it) }
            .distinctBy { it.packageName to it.activityName }
            .filterNot { it.packageName == context.packageName }
            .sortedWith(compareBy(AppEntry::packageName, AppEntry::activityName))
    }

    private fun toLegacyEntry(packageManager: PackageManager, resolve: ResolveInfo): AppEntry? {
        val info = resolve.activityInfo ?: return null
        val application = info.applicationInfo ?: return null
        val packageName = info.packageName
        val packageInfo = runCatching {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        }.getOrNull()
        val label = resolve.loadLabel(packageManager)?.toString()?.trim()?.ifEmpty { null }
            ?: application.loadLabel(packageManager)?.toString()?.trim()?.ifEmpty { null }
            ?: packageName
        return AppEntry(
            packageName = packageName, activityName = info.name,
            installedLabel = label, label = label,
            versionCode = packageInfo?.longVersionCode ?: 0,
            isSystem = application.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            lastUpdateTime = packageInfo?.lastUpdateTime ?: 0,
            key = AppKey(
                profileSerial = systemGateway.profileSerial(Process.myUserHandle()) ?: 0L,
                packageName = packageName,
                activityName = info.name,
                user = Process.myUserHandle(),
            ),
        )
    }

    private fun changed() {
        callbacks.tryEmit(Unit)
    }

    internal companion object {
        const val MAX_SHORTCUTS_PER_PACKAGE = 16
        const val MAX_SHORTCUTS_PER_PROFILE = 96
        const val MAX_LABEL_LENGTH = 256
    }
}
