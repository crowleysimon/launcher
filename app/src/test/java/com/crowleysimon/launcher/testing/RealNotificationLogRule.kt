package com.crowleysimon.launcher.testing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.notifications.NotificationLog
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Swaps the graph's in-memory notification log for a real
 * [com.crowleysimon.launcher.notifications.DataStoreNotificationLog] over a real
 * preferences file, for the whole test.
 *
 * This has to be a rule rather than a `@Before` block: Dagger resolves the
 * binding the first time anything asks for it, and the compose rule launches
 * `MainActivity` — which asks — while the rules are still being applied. A rule
 * ordered ahead of the Hilt rule gets its turn first, and the Robolectric
 * environment (so `ApplicationProvider`) is already live inside `evaluate()`.
 *
 * [prepare] runs against a **first** store over the same file, with its own
 * scope, which is cancelled before the graph's store opens. That is what makes
 * "read back after a restart" a restart of the store rather than a shared
 * in-memory instance.
 */
class RealNotificationLogRule(
    private val prepare: (suspend (NotificationLog) -> Unit)? = null,
) : TestRule {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val context = context()
            val file = context.cacheDir.resolve("test-notification-log-${UUID.randomUUID()}.preferences_pb")
            if (prepare != null) {
                val prepScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                try {
                    val first = testNotificationLogOn(file, prepScope)
                    runBlocking { prepare(first) }
                } finally {
                    prepScope.cancel()
                }
            }
            TestDoubles.notificationLogOverride = testNotificationLogOn(file, scope)
            try {
                base.evaluate()
            } finally {
                TestDoubles.notificationLogOverride = null
                scope.cancel()
            }
        }
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()
}
