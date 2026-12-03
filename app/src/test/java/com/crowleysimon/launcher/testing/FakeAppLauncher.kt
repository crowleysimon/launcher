package com.crowleysimon.launcher.testing

import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppLauncher
import android.content.Intent

/** Records launches and can be told to fail, for launch-error paths. */
class FakeAppLauncher : AppLauncher {
    val launched = mutableListOf<Intent>()
    var succeed = true

    /** Actions that fail even when [succeed] is true (targeted fallback tests). */
    var failActions: Set<String> = emptySet()

    override fun launch(entry: AppEntry): Boolean = launchIntent(entry.launchIntent)

    override fun launchIntent(intent: Intent): Boolean {
        if (!succeed || intent.action in failActions) return false
        launched += intent
        return true
    }
}
