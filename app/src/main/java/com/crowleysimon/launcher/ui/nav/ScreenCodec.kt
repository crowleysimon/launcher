package com.crowleysimon.launcher.ui.nav

import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * Stable string form for [Screen] entries in the activity's saved state. Text
 * arguments are Base64-encoded so package names and labels may contain any
 * character, including the codec's own separator.
 */
object ScreenCodec {
    private const val SEPARATOR = ":"

    private const val HOME = "home"
    private const val HOME_MENU = "home-menu"
    private const val ALL_APPS = "allapps"
    private const val APP_ACTIONS = "actions"
    private const val SLOT_PICKER = "slots"
    private const val RENAME = "rename"
    private const val SETTINGS = "settings"
    private const val HIDDEN_APPS = "hidden"
    private const val NOTIFICATION_FILTER = "notification-filter"
    private const val NOTIFICATION_LOG = "notification-log"
    private const val DEFAULT_HOME = "default-home"

    fun encode(screen: Screen): String = when (screen) {
        Screen.Home -> HOME
        is Screen.HomeMenu -> listOf(
            HOME_MENU,
            encodeText(screen.packageName),
            encodeText(screen.label),
        ).joinToString(SEPARATOR)

        is Screen.AllApps -> "$ALL_APPS$SEPARATOR${screen.assignSlot ?: ""}"
        is Screen.AppActions -> "$APP_ACTIONS$SEPARATOR${encodeText(screen.packageName)}"
        is Screen.SlotPicker -> "$SLOT_PICKER$SEPARATOR${encodeText(screen.packageName)}"
        is Screen.Rename -> "$RENAME$SEPARATOR${encodeText(screen.packageName)}"
        Screen.Settings -> SETTINGS
        Screen.HiddenApps -> HIDDEN_APPS
        Screen.NotificationFilter -> NOTIFICATION_FILTER
        Screen.NotificationLog -> NOTIFICATION_LOG
        Screen.DefaultHome -> DEFAULT_HOME
    }

    fun decode(value: String): Screen? {
        val parts = value.split(SEPARATOR, limit = 3)
        return when (parts[0]) {
            HOME -> if (parts.size == 1) Screen.Home else null
            HOME_MENU -> if (parts.size == 3) {
                val packageName = decodeText(parts[1]) ?: return null
                val label = decodeText(parts[2]) ?: return null
                Screen.HomeMenu(packageName, label)
            } else {
                null
            }

            ALL_APPS -> if (parts.size == 2) {
                if (parts[1].isEmpty()) {
                    Screen.AllApps()
                } else {
                    parts[1].toIntOrNull()?.let(Screen::AllApps)
                }
            } else {
                null
            }

            APP_ACTIONS -> decodePackage(parts)?.let(Screen::AppActions)
            SLOT_PICKER -> decodePackage(parts)?.let(Screen::SlotPicker)
            RENAME -> decodePackage(parts)?.let(Screen::Rename)
            SETTINGS -> if (parts.size == 1) Screen.Settings else null
            HIDDEN_APPS -> if (parts.size == 1) Screen.HiddenApps else null
            NOTIFICATION_FILTER -> if (parts.size == 1) Screen.NotificationFilter else null
            NOTIFICATION_LOG -> if (parts.size == 1) Screen.NotificationLog else null
            DEFAULT_HOME -> if (parts.size == 1) Screen.DefaultHome else null
            else -> null
        }
    }

    private fun decodePackage(parts: List<String>): String? =
        if (parts.size == 2) decodeText(parts[1]) else null

    private fun encodeText(value: String): String =
        Base64.getUrlEncoder().withoutPadding()
            .encodeToString(value.toByteArray(StandardCharsets.UTF_8))

    private fun decodeText(value: String): String? = runCatching {
        String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)
    }.getOrNull()
}
