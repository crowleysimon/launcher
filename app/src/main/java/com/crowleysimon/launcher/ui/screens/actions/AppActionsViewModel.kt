package com.crowleysimon.launcher.ui.screens.actions

import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.launcher.apps.AppEntry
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

/** Actions for one profile/component stable ID, with explicitly package-global settings. */
@HiltViewModel
class AppActionsViewModel @Inject constructor(
    private val repository: InstalledAppsRepository,
    private val settings: SettingsStore,
    private val access: NotificationAccess,
    private val launcher: com.crowleysimon.launcher.apps.AppLauncher,
) : ViewModel() {
    private val packageNameToResolve = MutableStateFlow<String?>(null)
    private val _events = Channel<AppActionsEvent>(Channel.BUFFERED)
    val events: Flow<AppActionsEvent> = _events.receiveAsFlow()

    val state: StateFlow<AppActionsUiState> =
        combine(
            packageNameToResolve, repository.entries, settings.slots, settings.filtered, access.granted,
        ) { reference, entries, slots, filtered, granted ->
            val entry = InstalledAppsRepository.resolve(entries, reference.orEmpty())
            AppActionsUiState(
                label = entry?.label ?: reference.orEmpty(),
                installedLabel = entry?.installedLabel.orEmpty(),
                packageName = entry?.packageName ?: reference.orEmpty(),
                pinnedSlot = entry?.let {
                    Slots.slotOf(slots, it.stableId, it.packageName)?.plus(1)
                },
                notificationAccessGranted = granted,
                actions = entry?.let { actionsFor(it, slots, filtered) } ?: emptyList(),
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, AppActionsUiState())

    fun bind(packageName: String) {
        this.packageNameToResolve.value = packageName
    }

    fun activate(action: AppAction) {
        val entry = repository.entry(packageNameToResolve.value ?: return) ?: return
        val pkg = entry.packageName
        viewModelScope.launch {
            when (action) {
                AppAction.AssignSlot -> _events.send(AppActionsEvent.OpenSlotPicker)
                AppAction.RemoveSlot -> Slots.slotOf(
                    settings.slots.first(), entry.stableId, entry.packageName,
                )?.let { settings.clearSlot(it) }
                AppAction.Rename -> _events.send(AppActionsEvent.OpenRename)
                AppAction.ResetName -> _events.send(AppActionsEvent.ConfirmResetName)
                AppAction.Hide -> _events.send(AppActionsEvent.ConfirmHide)
                AppAction.FilterNotifications -> settings.filter(pkg)
                AppAction.AllowNotifications -> settings.unfilter(pkg)
                AppAction.AppInfo -> launcher.launchIntent(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$pkg".toUri()),
                )
                AppAction.Uninstall -> _events.send(AppActionsEvent.ConfirmUninstall)
            }
        }
    }

    fun confirmUninstall() {
        val pkg = repository.entry(packageNameToResolve.value ?: return)?.packageName ?: return
        launcher.launchIntent(Intent(Intent.ACTION_DELETE, "package:$pkg".toUri()))
    }

    fun confirmResetName() {
        val pkg = repository.entry(packageNameToResolve.value ?: return)?.packageName ?: return
        viewModelScope.launch { settings.clearLabel(pkg) }
    }

    fun confirmHide() {
        val pkg = repository.entry(packageNameToResolve.value ?: return)?.packageName ?: return
        viewModelScope.launch {
            settings.hide(pkg) // Explicitly package-global, as are labels and notification filters.
            _events.send(AppActionsEvent.Pop)
        }
    }

    private fun actionsFor(
        entry: AppEntry,
        slots: List<String?>,
        filtered: Set<String>,
    ): List<AppAction> = buildList {
        val pinned = Slots.slotOf(slots, entry.stableId, entry.packageName) != null
        add(AppAction.AssignSlot)
        if (pinned) add(AppAction.RemoveSlot)
        add(AppAction.Rename)
        if (entry.label != entry.installedLabel) add(AppAction.ResetName)
        add(AppAction.Hide)
        add(if (entry.packageName in filtered) AppAction.AllowNotifications else AppAction.FilterNotifications)
        add(AppAction.AppInfo)
        if (!entry.isSystem) add(AppAction.Uninstall)
    }
}
