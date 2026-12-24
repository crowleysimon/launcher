package com.crowleysimon.launcher.settings

/**
 * The nine home-grid pins, as an immutable list. Assigning an app that is
 * already pinned moves it; nothing can be pinned twice.
 */
object Slots {
    const val COUNT = 9

    fun empty(): List<String?> = List(COUNT) { null }

    fun assign(current: List<String?>, packageName: String, index: Int): List<String?> {
        require(index in 0 until COUNT) { "slot index out of range: $index" }
        return current.mapIndexed { i, occupant ->
            when {
                i == index -> packageName
                occupant == packageName -> null
                else -> occupant
            }
        }
    }

    fun clear(current: List<String?>, index: Int): List<String?> {
        require(index in 0 until COUNT) { "slot index out of range: $index" }
        return current.mapIndexed { i, occupant -> if (i == index) null else occupant }
    }

    fun slotOf(current: List<String?>, packageName: String): Int? =
        current.indexOf(packageName).takeIf { it >= 0 }

    fun slotOf(current: List<String?>, stableId: String, legacyPackageName: String): Int? =
        slotOf(current, stableId) ?: slotOf(current, legacyPackageName)
}
