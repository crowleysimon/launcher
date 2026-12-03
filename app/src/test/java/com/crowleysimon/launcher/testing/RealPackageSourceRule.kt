package com.crowleysimon.launcher.testing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.PackageManagerSource
import kotlinx.coroutines.Dispatchers
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Swaps the graph's fake catalogue for the real [PackageManagerSource], so the
 * manifest receiver has a real `PackageManager` to re-query when the system says
 * a package changed.
 *
 * A rule rather than a `@Before` block, for the same reason as
 * [RealNotificationLogRule]: Dagger resolves the binding when the compose rule
 * launches `MainActivity`, which is before `@Before` runs.
 */
class RealPackageSourceRule : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val context: Context = ApplicationProvider.getApplicationContext()
            TestDoubles.packageSourceOverride = PackageManagerSource(context, Dispatchers.IO)
            try {
                base.evaluate()
            } finally {
                TestDoubles.packageSourceOverride = null
            }
        }
    }
}
