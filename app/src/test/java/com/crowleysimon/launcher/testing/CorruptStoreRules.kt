package com.crowleysimon.launcher.testing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.di.DataStoreModule
import com.crowleysimon.launcher.notifications.DataStoreNotificationLog
import java.util.UUID
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Points the graph's notification log at a corrupt throwaway file through the
 * **production** [DataStoreModule] factory, so the real corruption handler is
 * the code under test. Ordered before the Hilt rule, which is when the graph
 * resolves the binding.
 */
class CorruptLogStoreRule : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val file = context.cacheDir.resolve("corrupt-log-${UUID.randomUUID()}.preferences_pb")
            file.writeText("not a data store")
            TestDoubles.notificationLogOverride = DataStoreNotificationLog(
                DataStoreModule.notificationLogDataStore(context, file),
            )
            try {
                base.evaluate()
            } finally {
                TestDoubles.notificationLogOverride = null
            }
        }
    }
}

/** The settings half of [CorruptLogStoreRule]. */
class CorruptSettingsStoreRule : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val file = context.cacheDir.resolve("corrupt-settings-${UUID.randomUUID()}.preferences_pb")
            file.writeText("not a data store")
            TestDoubles.settingsStoreOverride = DataStoreModule.settingsStore(context, file)
            try {
                base.evaluate()
            } finally {
                TestDoubles.settingsStoreOverride = null
            }
        }
    }
}
