package com.crowleysimon.launcher.notifications

import android.app.PendingIntent
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The notification content intents we can still send. A PendingIntent cannot be
 * persisted, so this is memory only: after process death the log falls back to
 * launching the app.
 */
@Singleton
class NotificationOpenTargets @Inject constructor() {
    private val targets = LinkedHashMap<String, PendingIntent>()

    fun put(key: String, intent: PendingIntent?) {
        if (intent == null) return
        synchronized(targets) {
            targets.remove(key)
            targets[key] = intent
            while (targets.size > CAP) {
                targets.remove(targets.keys.first())
            }
        }
    }

    fun get(key: String): PendingIntent? = synchronized(targets) { targets[key] }

    fun remove(key: String) {
        synchronized(targets) { targets.remove(key) }
    }

    internal fun sizeForTest(): Int = synchronized(targets) { targets.size }

    companion object {
        const val CAP = 50
    }
}
