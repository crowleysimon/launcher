package com.crowleysimon.launcher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.crowleysimon.family.ui.theme.FamilyAccent
import com.crowleysimon.family.ui.theme.FamilyTheme

/** Cool Graphite hue shared with Settings so system chrome feels unified. */
val LauncherAccent = FamilyAccent(
    lightPrimary = Color(0xFF4F5966),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFE2E6EC),
    lightOnPrimaryContainer = Color(0xFF1C2128),
    darkPrimary = Color(0xFFC0C7D1),
    darkOnPrimary = Color(0xFF14191F),
    darkPrimaryContainer = Color(0xFF2B323C),
    darkOnPrimaryContainer = Color(0xFFDFE4EA),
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
