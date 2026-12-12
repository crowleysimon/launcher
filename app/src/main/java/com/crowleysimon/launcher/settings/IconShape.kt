package com.crowleysimon.launcher.settings

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape

enum class IconShape {
    ROUNDED_SQUARE,
    CIRCLE,
    SQUIRCLE,
    SQUARE,
    TEARDROP,
    ;

    fun step(direction: Int): IconShape {
        val all = entries
        return all[(ordinal + direction).mod(all.size)]
    }

    fun toComposeShape(): Shape = when (this) {
        ROUNDED_SQUARE -> RoundedCornerShape(percent = 24)
        CIRCLE -> CircleShape
        SQUIRCLE -> RoundedCornerShape(percent = 36)
        SQUARE -> RoundedCornerShape(percent = 10)
        TEARDROP -> RoundedCornerShape(
            topStartPercent = 50,
            topEndPercent = 50,
            bottomStartPercent = 50,
            bottomEndPercent = 14,
        )
    }

    companion object {
        val DEFAULT = ROUNDED_SQUARE

        fun parseOrNull(raw: String?): IconShape? =
            entries.firstOrNull { it.name == raw }
    }
}

val LocalIconShape = staticCompositionLocalOf { IconShape.DEFAULT }
