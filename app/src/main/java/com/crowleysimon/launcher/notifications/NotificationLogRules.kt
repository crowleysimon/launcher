package com.crowleysimon.launcher.notifications

/** Bounded log ordering: newest first, updates replace, oldest fall off the end. */
object NotificationLogRules {
    const val CAP = 50

    fun record(
        current: List<FilteredNotification>,
        incoming: FilteredNotification,
    ): List<FilteredNotification> =
        (listOf(incoming) + current.filterNot { it.key == incoming.key }).take(CAP)

    fun remove(current: List<FilteredNotification>, key: String): List<FilteredNotification> =
        current.filterNot { it.key == key }
}
