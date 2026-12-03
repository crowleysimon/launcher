package com.crowleysimon.launcher.notifications

/** One filtered notification as it appears in the log. [key] is the SBN identity. */
data class FilteredNotification(
    val key: String,
    val packageName: String,
    val title: String?,
    val text: String?,
    val postedAt: Long,
)
