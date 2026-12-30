package com.crowleysimon.launcher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.crowleysimon.family.ui.theme.FamilyAccent
import com.crowleysimon.family.ui.theme.FamilyTheme

/** Cobalt accent palette from the family-ui v2 14-app hue map (§4.2). */
val LauncherAccent = FamilyAccent(
    lightPrimary = Color(0xFF2255D4),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFE8EFFD),
    lightOnPrimaryContainer = Color(0xFF0A1D4D),
    darkPrimary = Color(0xFF79A5FF),
    darkOnPrimary = Color(0xFF071226),
    darkPrimaryContainer = Color(0xFF14223C),
    darkOnPrimaryContainer = Color(0xFFDCE7FF),
)

@Composable
fun LauncherTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    FamilyTheme(
        accent = LauncherAccent,
        darkTheme = darkTheme,
        content = content,
    )
}
