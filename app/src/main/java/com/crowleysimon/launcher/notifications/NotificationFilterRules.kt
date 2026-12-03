package com.crowleysimon.launcher.notifications

/** The one filter decision: clearable, not our own, and on the list. */
object NotificationFilterRules {
    fun shouldFilter(
        packageName: String,
        ownPackage: String,
        isClearable: Boolean,
        filtered: Set<String>,
    ): Boolean = isClearable && packageName != ownPackage && packageName in filtered
}
