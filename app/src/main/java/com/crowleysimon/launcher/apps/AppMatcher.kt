package com.crowleysimon.launcher.apps

/**
 * Predictive T9 matching over app labels: digit groups must match the start of
 * consecutive words, so `46 627` finds "Google Maps" and `78673` finds
 * "Play Store" via its second word.
 */
object AppMatcher {
    fun matches(label: String, query: String): Boolean {
        val groups = query.split('0').filter { it.isNotEmpty() }
        if (groups.isEmpty()) return true

        val digits = AppLabel.words(label).map(T9::digitsFor)
        if (groups.size > digits.size) return false

        for (start in 0..digits.size - groups.size) {
            val hit = groups.indices.all { offset ->
                val word = digits[start + offset]
                word.length >= groups[offset].length && word.startsWith(groups[offset])
            }
            if (hit) return true
        }
        return false
    }

    fun filter(entries: List<AppEntry>, query: String, hidden: Set<String>): List<AppEntry> =
        entries.filter { it.packageName !in hidden && matches(it.label, query) }
}
