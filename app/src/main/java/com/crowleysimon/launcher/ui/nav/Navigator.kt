package com.crowleysimon.launcher.ui.nav

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import javax.inject.Inject

class Navigator @Inject constructor() {
    private val stack: SnapshotStateList<Screen> = mutableStateListOf(Screen.Home)

    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun push(screen: Screen) {
        stack.add(screen)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun replaceTop(screen: Screen) {
        stack[stack.lastIndex] = screen
    }

    fun popToRoot() {
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /** Pops until the top screen matches, leaving the root in place at worst. */
    fun popUntil(predicate: (Screen) -> Boolean) {
        while (stack.size > 1 && !predicate(stack.last())) {
            stack.removeAt(stack.lastIndex)
        }
    }

    /** The stack as stable strings for [android.os.Bundle] saved state. */
    fun snapshot(): ArrayList<String> = ArrayList(stack.map(ScreenCodec::encode))

    /**
     * Replaces the stack from a saved snapshot. Returns false for an empty or
     * wholly unreadable snapshot, leaving the current (root) stack untouched.
     */
    fun restore(snapshot: List<String>): Boolean {
        val restored = snapshot.mapNotNull(ScreenCodec::decode)
        if (restored.isEmpty()) return false
        stack.clear()
        if (restored.first() != Screen.Home) stack.add(Screen.Home)
        stack.addAll(restored)
        return true
    }
}
