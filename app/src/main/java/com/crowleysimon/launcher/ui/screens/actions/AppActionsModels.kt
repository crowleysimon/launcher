package com.crowleysimon.launcher.ui.screens.actions

/** The per-app actions, in menu order. */
enum class AppAction {
    AssignSlot,
    RemoveSlot,
    Rename,
    ResetName,
    Hide,
    FilterNotifications,
    AllowNotifications,
    AppInfo,
    Uninstall,
}

sealed interface AppActionsEvent {
    data object Pop : AppActionsEvent
    data object OpenSlotPicker : AppActionsEvent
    data object OpenRename : AppActionsEvent
    data object ConfirmResetName : AppActionsEvent
    data object ConfirmHide : AppActionsEvent
    data object ConfirmUninstall : AppActionsEvent
}

data class AppActionsUiState(
    val label: String = "",
    /** The installed name, shown when a reset asks what the label returns to. */
    val installedLabel: String = "",
    val packageName: String = "",
    val pinnedSlot: Int? = null,
    val notificationAccessGranted: Boolean = false,
    val actions: List<AppAction> = emptyList(),
)
