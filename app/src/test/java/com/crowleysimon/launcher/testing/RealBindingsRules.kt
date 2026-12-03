package com.crowleysimon.launcher.testing

import android.app.role.RoleManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.IntentAppLauncher
import com.crowleysimon.launcher.ui.AndroidHomeRole
import com.crowleysimon.launcher.ui.AndroidNotificationAccess
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Shadows.shadowOf

/**
 * Rules that swap one graph seam for its production implementation for the
 * whole test. They must be ordered ahead of the Hilt and compose rules: the
 * bindings are resolved when the compose rule launches `MainActivity`, which
 * happens before `@Before` runs, and the Robolectric environment is already
 * live inside `evaluate()`.
 *
 * Unlike [RealNotificationLogRule] these use [TestDoubles] overrides rather
 * than a whole test module because the real bindings (RoleManager,
 * NotificationManager, `startActivity`) all read live Android state the test
 * drives through Robolectric shadows.
 */
class RealAppLauncherRule : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            TestDoubles.appLauncherOverride = IntentAppLauncher(context())
            try {
                base.evaluate()
            } finally {
                TestDoubles.appLauncherOverride = null
            }
        }
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()
}

/**
 * The production [AndroidHomeRole]. [held] is the shadow's role state at graph
 * build time, which decides the cold-start route (explainer vs grid); tests can
 * change the live state afterwards through `shadowOf(roleManager)`.
 */
class RealHomeRoleRule(
    private val held: Boolean = false,
    private val available: Boolean = true,
) : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val context = context()
            val shadow = shadowOf(context.getSystemService(RoleManager::class.java))
            if (available) shadow.addAvailableRole(RoleManager.ROLE_HOME)
            if (held) shadow.addHeldRole(RoleManager.ROLE_HOME)
            TestDoubles.homeRoleOverride = AndroidHomeRole(context)
            try {
                base.evaluate()
            } finally {
                TestDoubles.homeRoleOverride = null
            }
        }
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()
}

/** The production [AndroidNotificationAccess]. */
class RealNotificationAccessRule : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            TestDoubles.notificationAccessOverride = AndroidNotificationAccess(context())
            try {
                base.evaluate()
            } finally {
                TestDoubles.notificationAccessOverride = null
            }
        }
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()
}
