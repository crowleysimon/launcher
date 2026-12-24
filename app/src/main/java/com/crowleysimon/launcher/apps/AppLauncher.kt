package com.crowleysimon.launcher.apps

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Launching seam: test doubles record launches instead of starting Android activities. */
interface AppLauncher {
    fun launch(entry: AppEntry): Boolean
    fun launchIntent(intent: Intent): Boolean
    fun launchRoleRequest(intent: Intent): Boolean = launchIntent(intent)
    fun setRoleRequestLauncher(launcher: ((Intent) -> Boolean)?) = Unit
}

@Singleton
class IntentAppLauncher @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppLauncher {
    @Volatile private var roleRequestLauncher: ((Intent) -> Boolean)? = null

    override fun setRoleRequestLauncher(launcher: ((Intent) -> Boolean)?) {
        roleRequestLauncher = launcher
    }

    /** Activity-owned role requests must not gain NEW_TASK. */
    override fun launchRoleRequest(intent: Intent): Boolean =
        roleRequestLauncher?.invoke(intent) ?: false

    override fun launch(entry: AppEntry): Boolean {
        val apps = context.getSystemService(LauncherApps::class.java)
        if (apps != null && entry.key.profileSerial != null) {
            return runCatching {
                val options = ActivityOptions.makeBasic().toBundle()
                if (entry.isShortcut) {
                    apps.startShortcut(entry.packageName, entry.key.shortcutId!!, null, options, entry.key.user)
                } else {
                    apps.startMainActivity(entry.componentName, entry.key.user, null, options)
                }
                true
            }.getOrDefault(false)
        }
        // Only legacy in-memory identities use Context; profile catalogue entries use LauncherApps.
        return start(entry.launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
        ))
    }

    /** Do not propagate RESET_TASK_IF_NEEDED into system/uninstall flows. */
    override fun launchIntent(intent: Intent): Boolean = start(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun start(intent: Intent): Boolean = runCatching { context.startActivity(intent) }.isSuccess
}
