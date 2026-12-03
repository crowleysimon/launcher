package com.crowleysimon.launcher.settings

/**
 * One-time seeding for a fresh install: fill empty grid slots in priority order
 * with whichever candidate packages the device actually has. Runs once (the
 * caller marks it), so a user who clears a slot never gets it refilled.
 */
object DefaultSeeds {
    /** Priority order; first installed package per entry wins. */
    val CANDIDATES: List<List<String>> = listOf(
        listOf("com.android.dialer", "com.google.android.dialer"),
        listOf("com.android.messaging", "com.google.android.apps.messaging"),
        listOf("com.android.contacts"),
        listOf("com.android.camera2", "org.lineageos.aperture", "com.google.android.GoogleCamera"),
        listOf("com.android.browser", "org.lineageos.jelly", "com.android.chrome"),
        listOf("com.android.deskclock", "com.google.android.deskclock"),
        listOf("com.android.documentsui"),
        listOf("com.android.settings"),
        listOf("com.android.calculator2", "com.google.android.calculator"),
        listOf("com.android.calendar", "com.google.android.calendar"),
        listOf("com.android.gallery3d"),
        listOf("com.android.music", "org.lineageos.eleven"),
        listOf("com.android.soundrecorder", "org.lineageos.recorder"),
    )

    fun fill(current: List<String?>, installed: Set<String>): List<String?> {
        val used = current.filterNotNull().toMutableSet()
        val result = current.toMutableList()

        for (candidates in CANDIDATES) {
            val packageName = candidates.firstOrNull { it in installed && it !in used } ?: continue
            val slot = result.indexOfFirst { it == null }
            if (slot < 0) break
            result[slot] = packageName
            used += packageName
        }

        return result
    }
}
