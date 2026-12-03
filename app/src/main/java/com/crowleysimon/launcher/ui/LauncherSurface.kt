package com.crowleysimon.launcher.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.crowleysimon.launcher.ui.theme.HomePalette

/**
 * The launcher window chrome: Home stays transparent so the system-drawn
 * wallpaper shows through, other screens paint the theme background, and the
 * dim scrim covers the whole Home window.
 *
 * Home is the exception to the light theme: its wallpaper does not get lighter
 * in day mode, so both its content and its status-bar icons stay light. A
 * dedicated status-bar scrim is never lighter than
 * [MIN_STATUS_BAR_SCRIM_ALPHA], so those icons stay readable even when the
 * user has turned the rest of the wallpaper dim off. Other screens return to
 * the theme's own choice.
 */
@Composable
fun LauncherSurface(
    onHome: Boolean,
    wallpaperDim: Float,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val activity = LocalActivity.current
    val lightStatusBarIcons = onHome || darkTheme
    SideEffect {
        activity?.let {
            WindowCompat.getInsetsController(it.window, it.window.decorView)
                .isAppearanceLightStatusBars = !lightStatusBarIcons
        }
    }

    val density = LocalDensity.current
    val statusBarHeight = with(density) {
        WindowInsets.statusBars.getTop(this).toDp()
    }
    val statusBarScrimHeight = maxOf(MIN_STATUS_BAR_SCRIM_HEIGHT, statusBarHeight)

    Surface(
        modifier = modifier.fillMaxSize(),
        color = if (onHome) Color.Transparent else MaterialTheme.colorScheme.background,
        // A transparent colour has no on-colour in the scheme; without this,
        // Surface would fall back to the default black content colour.
        contentColor = if (onHome) {
            HomePalette.OnWallpaper
        } else {
            MaterialTheme.colorScheme.onBackground
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (onHome) {
                // Split the dim into a status-bar strip and the rest of the
                // wallpaper. The strip keeps its own minimum so the light
                // status icons never land on an un-dimmed bright wallpaper.
                Column(
                    modifier = Modifier
                        .matchParentSize()
                        .testTag("home-scrim"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(statusBarScrimHeight)
                            .background(
                                Color.Black.copy(
                                    alpha = maxOf(wallpaperDim, MIN_STATUS_BAR_SCRIM_ALPHA),
                                ),
                            )
                            .testTag("home-status-scrim"),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Color.Black.copy(alpha = wallpaperDim)),
                    )
                }
            }
            content()
        }
    }
}

/** The status bar is always at least this dark, even with the dim turned off. */
private const val MIN_STATUS_BAR_SCRIM_ALPHA = 0.6f

/** Fallback for windows that report no status-bar inset (e.g. Robolectric). */
private val MIN_STATUS_BAR_SCRIM_HEIGHT = 28.dp
