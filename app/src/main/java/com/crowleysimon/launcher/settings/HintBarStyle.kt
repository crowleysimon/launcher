package com.crowleysimon.launcher.settings

import com.crowleysimon.family.ui.components.FamilyHintBarStyle

enum class HintBarStyle {
    DEFAULT,
    COMPACT,
    OFF,
    ;

    fun toFamily(): FamilyHintBarStyle = when (this) {
        DEFAULT -> FamilyHintBarStyle.DEFAULT
        COMPACT -> FamilyHintBarStyle.COMPACT
        OFF -> FamilyHintBarStyle.OFF
    }

    companion object {
        fun fromFamily(style: FamilyHintBarStyle): HintBarStyle = when (style) {
            FamilyHintBarStyle.DEFAULT -> DEFAULT
            FamilyHintBarStyle.COMPACT -> COMPACT
            FamilyHintBarStyle.OFF -> OFF
        }
    }
}
