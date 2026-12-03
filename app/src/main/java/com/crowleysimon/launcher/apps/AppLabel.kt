package com.crowleysimon.launcher.apps

import java.text.Normalizer
import java.util.Locale

/**
 * Folding and word splitting for T9 matching. Kept separate from the UI so the
 * whole policy is exhaustively unit-testable.
 */
object AppLabel {
    private val MARKS = Regex("\\p{M}+")
    private val NON_LETTERS = Regex("[^a-z]+")
    private val TRANSLITERATIONS = mapOf(
        'ß' to "ss",
        'æ' to "ae",
        'œ' to "oe",
        'ø' to "o",
        'đ' to "d",
    )

    /** Accent-folded, lower-cased label used only for matching. */
    fun fold(label: String): String {
        val lowered = Normalizer.normalize(label, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase(Locale.ROOT)
        return buildString(lowered.length) {
            lowered.forEach { append(TRANSLITERATIONS[it] ?: it) }
        }
    }

    /** The folded label split into letter-only words, in order. */
    fun words(label: String): List<String> =
        fold(label).split(NON_LETTERS).filter { it.isNotEmpty() }
}
