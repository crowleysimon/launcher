package com.crowleysimon.launcher.apps

import java.text.Collator
import java.util.Locale

/** Locale-aware alphabetical ordering for the all-apps list. */
object AppSorter {
    fun sortedByLabel(
        entries: List<AppEntry>,
        locale: Locale = Locale.getDefault(),
    ): List<AppEntry> {
        val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
        val byLabel = Comparator<AppEntry> { left, right -> collator.compare(left.label, right.label) }
        return entries.sortedWith(
            byLabel.thenBy { it.packageName }
                .thenBy { it.key.profileSerial ?: Long.MAX_VALUE }
                .thenBy { it.activityName }
                .thenBy { it.key.shortcutId.orEmpty() },
        )
    }
}
