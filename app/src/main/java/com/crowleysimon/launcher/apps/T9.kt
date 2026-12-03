package com.crowleysimon.launcher.apps

/** T9 letter-to-digit mapping (abc = 2 … wxyz = 9). */
object T9 {
    private val DIGITS: Map<Char, Int> = buildMap {
        listOf("abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz")
            .forEachIndexed { index, letters ->
                letters.forEach { put(it, index + 2) }
            }
    }

    /** Folded words are a-z only, so every character maps. */
    fun digitsFor(word: String): String = buildString {
        word.forEach { char -> DIGITS[char]?.let { append(it) } }
    }
}
