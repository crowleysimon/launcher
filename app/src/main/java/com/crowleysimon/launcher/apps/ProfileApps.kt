package com.crowleysimon.launcher.apps

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.ShortcutQuery
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

/** Small platform seam; tests drive catalogue policy without partial LauncherApps shadows. */
internal data class ProfileActivity(
    val component: ComponentName,
    val label: String,
    val isSystem: Boolean,
)

internal data class ProfileShortcut(
    val id: String,
    val activityName: String?,
    val label: String,
    val rank: Int,
    val lastChanged: Long,
    val enabled: Boolean,
    val declaredInManifest: Boolean,
    val dynamic: Boolean,
    val pinned: Boolean,
)

internal interface ProfileAppsGateway {
    val available: Boolean
    fun profiles(): List<UserHandle>
    fun isProfileEnabled(user: UserHandle): Boolean
    fun profileSerial(user: UserHandle): Long?
    fun activities(user: UserHandle): List<ProfileActivity>
    fun shortcuts(packageName: String, user: UserHandle): List<ProfileShortcut>
}

/** Only Android framework discovery lives here; errors are handled by the catalogue boundary. */
private class SystemProfileApps(context: Context) : ProfileAppsGateway {
    private val apps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val packageManager = context.packageManager
    override val available: Boolean get() = apps != null && users != null

    override fun profiles(): List<UserHandle> =
        apps?.profiles.orEmpty().ifEmpty { listOf(Process.myUserHandle()) }

    override fun isProfileEnabled(user: UserHandle): Boolean =
        runCatching {
            !users!!.isQuietModeEnabled(user) && users.isUserUnlocked(user)
        }.getOrDefault(false)

    override fun profileSerial(user: UserHandle): Long? =
        runCatching { users?.getSerialNumberForUser(user) }.getOrNull()

    override fun activities(user: UserHandle): List<ProfileActivity> =
        runCatching { apps?.getActivityList(null, user) }.getOrNull().orEmpty().map { info ->
            ProfileActivity(
                component = info.componentName,
                // Activity-specific equivalent of ResolveInfo.loadLabel (used by the legacy path).
                label = info.label?.toString()?.trim()?.ifBlank { null }
                    ?: info.applicationInfo.loadLabel(packageManager).toString(),
                isSystem = info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            )
        }

    override fun shortcuts(packageName: String, user: UserHandle): List<ProfileShortcut> {
        val query = ShortcutQuery().apply {
            setPackage(packageName)
            setQueryFlags(
                ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    ShortcutQuery.FLAG_MATCH_MANIFEST or
                    ShortcutQuery.FLAG_MATCH_PINNED,
            )
        }
        return runCatching { apps?.getShortcuts(query, user) }.getOrNull().orEmpty().map { info ->
            ProfileShortcut(
                id = info.id,
                activityName = info.activity?.className,
                label = info.shortLabel?.toString()?.trim()?.ifBlank { null }
                    ?: info.longLabel?.toString()?.trim().orEmpty(),
                rank = info.rank,
                lastChanged = info.lastChangedTimestamp,
                enabled = info.isEnabled,
                declaredInManifest = info.isDeclaredInManifest,
                dynamic = info.isDynamic,
                pinned = info.isPinned,
            )
        }
    }
}

internal fun systemProfileApps(context: Context): ProfileAppsGateway = SystemProfileApps(context)
