package com.crowleysimon.launcher.ui.nav

/**
 * One entry per screen. Variants are added wave by wave; [saveKey] entries must
 * stay stable so per-screen saveable state (focus memory) survives push/pop.
 */
sealed interface Screen {
    data object Home : Screen

    /** The two-row menu behind `*` on Home. */
    data class HomeMenu(val packageName: String, val label: String) : Screen

    /** The all-apps list; [assignSlot] is 1-based when choosing an app for a slot. */
    data class AllApps(val assignSlot: Int? = null) : Screen

    /** Per-app actions for one package. */
    data class AppActions(val packageName: String) : Screen

    /** The 1-9 slot picker for one package. */
    data class SlotPicker(val packageName: String) : Screen

    /** Rename one package (system IME). */
    data class Rename(val packageName: String) : Screen

    data object Settings : Screen

    /** Apps removed from the all-apps list. */
    data object HiddenApps : Screen

    /** The notification-access state and per-app filter list. */
    data object NotificationFilter : Screen

    /** The filtered-notification log. */
    data object NotificationLog : Screen

    /** Shown while the launcher is not the default home app. */
    data object DefaultHome : Screen
}

fun Screen.saveKey(): String = when (this) {
    Screen.Home -> "home"
    is Screen.HomeMenu -> "home-menu:$packageName"
    is Screen.AllApps -> "allapps:${assignSlot ?: -1}"
    is Screen.AppActions -> "actions:$packageName"
    is Screen.SlotPicker -> "slots:$packageName"
    is Screen.Rename -> "rename:$packageName"
    Screen.Settings -> "settings"
    Screen.HiddenApps -> "hidden"
    Screen.NotificationFilter -> "notification-filter"
    Screen.NotificationLog -> "notification-log"
    Screen.DefaultHome -> "default-home"
}
