package com.crowleysimon.launcher.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Foreground colours for Home. Home is the one screen that always sits on the
 * user's dimmed wallpaper, so it cannot use the Material light theme's dark
 * on-surface colours: those disappear into a dark wallpaper or scrim in day
 * mode. Keeping this palette separate makes that exception explicit.
 */
internal object HomePalette {
    /** Labels, icons' fallback letters and other primary Home text. */
    val OnWallpaper = Color(0xFFE6E4E1)

    /** Secondary Home text such as “+” and launch errors. */
    val MutedOnWallpaper = Color(0xFFB7C0C8)

    /** Focus ring and other Home accents that must read over a dark scrim. */
    val Accent = Color(0xFFC0C7D1)
}
