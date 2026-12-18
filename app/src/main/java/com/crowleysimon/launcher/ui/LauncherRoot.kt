package com.crowleysimon.launcher.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import com.crowleysimon.launcher.ui.nav.saveKey
import com.crowleysimon.launcher.ui.screens.allapps.AllAppsScreen
import com.crowleysimon.launcher.ui.screens.allapps.AllAppsViewModel

/** The app-wide controller, provided once in MainActivity. */
val LocalAppController = staticCompositionLocalOf<AppController> { error("No app controller") }

/**
 * Root of the single Compose tree: one Back handler, and the top screen renders
 * inside a per-screen saveable state provider (keyed by Screen.saveKey()) so
 * focus memory survives push/pop cycles.
 */
@Composable
fun LauncherRoot(
    navigator: Navigator,
    controller: AppController,
    role: HomeRole,
    wallpaperDim: Float,
    darkTheme: Boolean = isSystemInDarkTheme(),
) {
    val activity: Activity? = LocalActivity.current
    val roleHeld by role.held.collectAsStateWithLifecycle()

    BackHandler(enabled = true) {
        if (navigator.canGoBack) {
            navigator.pop()
        } else if (!roleHeld) {
            // Not the home app (Task 17), so Back behaves like any other app.
            activity?.finish()
        }
    }

    LaunchedEffect(roleHeld) {
        if (roleHeld && navigator.current is Screen.DefaultHome) {
            navigator.pop()
        }
    }

    val stateHolder = rememberSaveableStateHolder()
    val allAppsViewModel: AllAppsViewModel = hiltViewModel()
    DisposableEffect(navigator, stateHolder, allAppsViewModel) {
        navigator.onPop = { popped ->
            stateHolder.removeState(popped.saveKey())
            if (popped is Screen.AllApps) allAppsViewModel.clearQuery()
        }
        onDispose { navigator.onPop = null }
    }
    val onHome = navigator.current is Screen.Home
    LauncherSurface(onHome = onHome, wallpaperDim = wallpaperDim, darkTheme = darkTheme) {
        // Edge-to-edge is enabled in MainActivity; pad the content once at
        // the root so screens stay inside the status bar, side cutouts and
        // the top of the screen. The bottom (navigation bar) inset is left
        // to the HintBar, whose background owns it so its colour runs all
        // the way down to the bottom of the screen; the surface stays
        // full-bleed so Home keeps showing the wallpaper to the edges.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                    ),
                ),
        ) {
            when (val screen = navigator.current) {
                Screen.Home -> stateHolder.SaveableStateProvider(screen.saveKey()) {                    com.crowleysimon.launcher.ui.screens.home.HomeScreen(
                        navigator = navigator,
                        controller = controller,
                    )
                }

                is Screen.HomeMenu -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                    com.crowleysimon.launcher.ui.screens.home.HomeMenuScreen(navigator = navigator)
                }

                is Screen.AllApps -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                    AllAppsScreen(navigator = navigator, controller = controller)
                }

                is Screen.AppActions -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                    com.crowleysimon.launcher.ui.screens.actions.AppActionsScreen(
                        navigator = navigator,
                        controller = controller,
                    )
                }

                is Screen.SlotPicker -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                    com.crowleysimon.launcher.ui.screens.slots.SlotPickerScreen(
                        navigator = navigator,
                        controller = controller,
                    )
                }

                is Screen.Rename -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                    com.crowleysimon.launcher.ui.screens.rename.RenameScreen(
                        navigator = navigator,
                        controller = controller,
                    )
                }

                Screen.Settings -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                    com.crowleysimon.launcher.ui.screens.settings.SettingsScreen(
                        navigator = navigator,
                        controller = controller,
                    )
                }

                Screen.HiddenApps -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                    com.crowleysimon.launcher.ui.screens.hidden.HiddenAppsScreen(navigator = navigator)
                }

                Screen.NotificationFilter -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                    com.crowleysimon.launcher.ui.screens.filter.NotificationFilterScreen(
                        navigator = navigator,
                        controller = controller,
                    )
                }

                Screen.NotificationLog -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                    com.crowleysimon.launcher.ui.screens.log.NotificationLogScreen(
                        navigator = navigator,
                        controller = controller,
                    )
                }

                Screen.DefaultHome -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                    com.crowleysimon.launcher.ui.screens.defaulthome.DefaultHomeScreen(
                        navigator = navigator,
                        controller = controller,
                    )
                }
            }
        }
    }
}
