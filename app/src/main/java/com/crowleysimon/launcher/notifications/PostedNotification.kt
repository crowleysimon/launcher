package com.crowleysimon.launcher.notifications

import android.app.Notification
import android.app.PendingIntent

/** A primitive snapshot of a StatusBarNotification so the handler stays testable. */
data class PostedNotification(
    val key: String,
    val packageName: String,
    val title: String?,
    val text: String?,
    val postedAt: Long,
    val isClearable: Boolean,
    val contentIntent: PendingIntent?,
) {
    fun toLogEntry(): FilteredNotification = FilteredNotification(
        key = key,
        packageName = packageName,
        title = title.orEmpty(),
        text = text,
        postedAt = postedAt,
    )

    companion object {
        /** Title/text come from the notification extras, trimmed; blanks become null. */
        fun from(
            key: String,
            packageName: String,
            notification: Notification,
            postedAt: Long,
            isClearable: Boolean,
        ): PostedNotification = PostedNotification(
            key = key,
            packageName = packageName,
            title = extrasString(notification, Notification.EXTRA_TITLE),
            text = extrasString(notification, Notification.EXTRA_TEXT)
                ?: extrasString(notification, Notification.EXTRA_BIG_TEXT),
            postedAt = postedAt,
            isClearable = isClearable,
            contentIntent = notification.contentIntent,
        )

        private fun extrasString(notification: Notification, key: String): String? =
            notification.extras.getCharSequence(key)
                ?.toString()
                ?.trim()
                ?.ifBlank { null }
                ?.take(MAX_NOTIFICATION_TEXT_CHARS)

        /** Bound untrusted text before it reaches either memory or DataStore. */
        const val MAX_NOTIFICATION_TEXT_CHARS = 4_096
    }
}
