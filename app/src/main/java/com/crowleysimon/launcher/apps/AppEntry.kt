package com.crowleysimon.launcher.apps

import android.content.Intent

/** One launchable app, as the launcher sees it. */
data class AppEntry(
    val packageName: String,
    val activityName: String,
    /** The name shown everywhere: the custom label when one is set. */
    val label: String,
    /** The name the package manager reports, kept for “Reset name”. */
    val installedLabel: String = label,
    val versionCode: Long,
    val isSystem: Boolean,
    val launchIntent: Intent,
)
