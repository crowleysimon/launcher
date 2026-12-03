package com.crowleysimon.launcher.settings

import kotlin.math.abs

/** Preset scrim levels over the wallpaper; the launcher default is 55 %. */
object WallpaperDims {
    const val DEFAULT = 0.55f

    val PRESETS = listOf(0f, 0.2f, 0.4f, 0.55f, 0.7f, 0.85f)

    /** Steps through the presets, wrapping at both ends. */
    fun step(current: Float, direction: Int): Float {
        val nearest = PRESETS.minByOrNull { abs(it - current) } ?: DEFAULT
        val index = PRESETS.indexOf(nearest)
        return PRESETS[(index + direction).mod(PRESETS.size)]
    }
}
