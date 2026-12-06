package com.crowleysimon.launcher.ui.screens.actions

import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.settings.Slots
import com.crowleysimon.launcher.ui.NotificationAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Per-app actions for one package: assign/remove a grid slot, hide, open the
 * system app-info screen, or uninstall (after a confirm).
 */
@HiltViewModel
class AppActionsViewModel @Inject constructor(
    private val repository: InstalledAppsRepository,
    private val settings: SettingsStore,
    private val access: NotificationAccess,
    private val launcher: AppLauncher,
) : ViewModel() {
    private val packageName = MutableStateFlow<String?>(null)

    private val _events = Channel<AppActionsEvent>(Channel.BUFFERED)
    val events: Flow<AppActionsEvent> = _events.receiveAsFlow()

    val state: StateFlow<AppActionsUiState> =
        combine(
            packageName,
            repository.entries,
            settings.slots,
            settings.filtered,
            access.granted,
        ) { pkg, entries, slots, filtered, granted ->
            val entry = entries.firstOrNull { it.packageName == pkg }
            AppActionsUiState(
                label = entry?.label ?: pkg.orEmpty(),
                installedLabel = entry?.installedLabel.orEmpty(),
                packageName = pkg.orEmpty(),
                pinnedSlot = pkg?.let { Slots.slotOf(slots, it)?.plus(1) },
                notificationAccessGranted = granted,
                actions = entry?.let { actionsFor(it, slots, filtered) } ?: emptyList(),
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, AppActionsUiState())

    fun bind(packageName: String) {
        this.packageName.value = packageName
    }

    fun activate(action: AppAction) {
        val pkg = packageName.value ?: return
        viewModelScope.launch {
            when (action) {
                AppAction.AssignSlot -> _events.send(AppActionsEvent.OpenSlotPicker)

                AppAction.RemoveSlot -> {
                    Slots.slotOf(settings.slots.first(), pkg)?.let { settings.clearSlot(it) }
                }

                AppAction.Rename -> _events.send(AppActionsEvent.OpenRename)

                AppAction.ResetName -> _events.send(AppActionsEvent.ConfirmResetName)

                AppAction.Hide -> _events.send(AppActionsEvent.ConfirmHide)

                AppAction.FilterNotifications -> settings.filter(pkg)

                AppAction.AllowNotifications -> settings.unfilter(pkg)

                AppAction.AppInfo -> launcher.launchIntent(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        "package:$pkg".toUri(),
                    ),
                )

                AppAction.Uninstall -> _events.send(AppActionsEvent.ConfirmUninstall)
            }
        }
    }

    fun confirmUninstall() {
        val pkg = packageName.value ?: return
        launcher.launchIntent(Intent(Intent.ACTION_DELETE, "package:$pkg".toUri()))
    }

    fun confirmResetName() {
        val pkg = packageName.value ?: return
        viewModelScope.launch { settings.clearLabel(pkg) }
    }

    fun confirmHide() {
        val pkg = packageName.value ?: return
        viewModelScope.launch {
            settings.hide(pkg)
            _events.send(AppActionsEvent.Pop)
        }
    }

    private fun actionsFor(
        entry: AppEntry,
        slots: List<String?>,
        filtered: Set<String>,
    ): List<AppAction> = buildList {
        val pinned = Slots.slotOf(slots, entry.packageName) != null
        add(AppAction.AssignSlot)
        if (pinned) add(AppAction.RemoveSlot)
        add(AppAction.Rename)
        if (entry.label != entry.installedLabel) add(AppAction.ResetName)
        add(AppAction.Hide)
        add(
            if (entry.packageName in filtered) {
                AppAction.AllowNotifications
            } else {
                AppAction.FilterNotifications
            },
        )
        add(AppAction.AppInfo)
        if (!entry.isSystem) add(AppAction.Uninstall)
    }
}
