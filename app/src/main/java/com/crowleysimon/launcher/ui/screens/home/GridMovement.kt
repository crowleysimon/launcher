package com.crowleysimon.launcher.ui.screens.home

import android.view.KeyEvent

/** Pure 3×3 grid navigation: arrows wrap at the edges. */
object GridMovement {
    const val COLUMNS = 3
    const val ROWS = 3
    const val CELLS = COLUMNS * ROWS

    fun move(index: Int, keyCode: Int): Int {
        val current = index.coerceIn(0, CELLS - 1)
        val row = current / COLUMNS
        val column = current % COLUMNS
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> ((row + ROWS - 1) % ROWS) * COLUMNS + column
            KeyEvent.KEYCODE_DPAD_DOWN -> ((row + 1) % ROWS) * COLUMNS + column
            KeyEvent.KEYCODE_DPAD_LEFT -> row * COLUMNS + ((column + COLUMNS - 1) % COLUMNS)
            KeyEvent.KEYCODE_DPAD_RIGHT -> row * COLUMNS + ((column + 1) % COLUMNS)
            else -> current
        }
    }

    fun isActivate(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
}
