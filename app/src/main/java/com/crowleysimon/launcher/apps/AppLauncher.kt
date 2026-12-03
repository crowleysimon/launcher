package com.crowleysimon.launcher.apps

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Launching seam: the fake in tests records intents instead of starting them. */
interface AppLauncher {
    fun launch(entry: AppEntry): Boolean
    fun launchIntent(intent: Intent): Boolean

    /**
     * A role request must come from the activity that will receive its result.
     * The default keeps test doubles on their existing recording path.
     */
    fun launchRoleRequest(intent: Intent): Boolean = launchIntent(intent)

    /** Binds the activity-scoped launcher used by [launchRoleRequest]. */
    fun setRoleRequestLauncher(launcher: ((Intent) -> Boolean)?) = Unit
}

@Singleton
class IntentAppLauncher @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppLauncher {
    private var roleRequestLauncher: ((Intent) -> Boolean)? = null

    override fun setRoleRequestLauncher(launcher: ((Intent) -> Boolean)?) {
        roleRequestLauncher = launcher
    }

    /**
     * The role dialog must be started from an activity and without NEW_TASK,
     * otherwise the permission controller cannot identify this package.
     */
    override fun launchRoleRequest(intent: Intent): Boolean =
        roleRequestLauncher?.invoke(intent) ?: false

    /** Launching a pinned app resets its task, as launchers conventionally do. */
    override fun launch(entry: AppEntry): Boolean = start(
        entry.launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
        ),
    )

    /**
     * System screens and dialogs get a new task only. `RESET_TASK_IF_NEEDED`
     * made the package installer's uninstall flow cancel itself: its internal
     * launch inherits the caller's flags (2026-09-23).
     */
    override fun launchIntent(intent: Intent): Boolean = start(
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    private fun start(intent: Intent): Boolean = runCatching {
        context.startActivity(intent)
    }.isSuccess
}
