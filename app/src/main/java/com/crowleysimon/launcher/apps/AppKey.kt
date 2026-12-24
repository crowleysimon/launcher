package com.crowleysimon.launcher.apps

import android.os.Process
import android.os.UserHandle
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Stable identity of one launchable activity or shortcut in one Android profile.
 *
 * The persisted serial is Android's user serial, never a heading label or positional index.
 * The runtime [user] is resolved afresh when the package source enumerates currently available
 * profiles; only [persistedId] crosses saved navigation or preferences.
 * A null [profileSerial] is the inverse-compatible identity used by existing in-memory fakes.
 */
data class AppKey(
    val profileSerial: Long?,
    val packageName: String,
    val activityName: String,
    val shortcutId: String? = null,
    val user: UserHandle = Process.myUserHandle(),
) {
    val persistedId: String
        get() = if (profileSerial == null) {
            packageName // Read/write compatibility with pre-profile test doubles and preferences.
        } else {
            listOf(
                PROFILE_KEY_PREFIX,
                profileSerial.toString(),
                packageName.escaped(),
                activityName.escaped(),
                shortcutId.orEmpty().escaped(),
            ).joinToString("|")
        }

    companion object {
        const val PROFILE_KEY_PREFIX = "app2"

        fun legacy(packageName: String, activityName: String = "$packageName.MainActivity"): AppKey =
            AppKey(null, packageName, activityName)

        internal fun encoded(
            profileSerial: Long,
            packageName: String,
            activityName: String,
            shortcutId: String? = null,
        ): String = AppKey(profileSerial, packageName, activityName, shortcutId).persistedId
    }
}

private fun String.escaped(): String = URLEncoder.encode(this, StandardCharsets.UTF_8.name())
