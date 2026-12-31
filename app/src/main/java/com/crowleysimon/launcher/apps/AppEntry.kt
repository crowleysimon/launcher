package com.crowleysimon.launcher.apps

import android.content.ComponentName
import android.content.Intent

/**
 * One activity or shortcut in one profile. [iconRevision] advances on successful refreshes,
 * including package events that don't change versionCode. A shortcut retains its component plus
 * the stable shortcut ID in [key]. Existing package-only identities remain legacy-compatible.
 */
data class AppEntry(
    val packageName: String,
    val activityName: String,
    /** Display name, including the intentionally package-global custom label override. */
    val label: String,
    val installedLabel: String = label,
    val versionCode: Long = 1L,
    val isSystem: Boolean = true,
    val launchIntent: Intent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
        component = ComponentName(packageName, activityName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    },
    val key: AppKey = AppKey.legacy(packageName, activityName),
    val lastUpdateTime: Long = 0L,
    val iconRevision: Long = 0L,
) {
    val stableId: String get() = key.persistedId
    val isShortcut: Boolean get() = key.shortcutId != null
    val componentName: ComponentName
        get() = launchIntent.component ?: ComponentName(packageName, activityName)
}
