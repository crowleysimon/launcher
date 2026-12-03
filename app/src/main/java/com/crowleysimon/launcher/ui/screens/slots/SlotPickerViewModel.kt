package com.crowleysimon.launcher.ui.screens.slots

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.settings.Slots
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PickerSlot(
    val index: Int,
    val packageName: String?,
    val label: String?,
)

data class SlotPickerUiState(
    val appLabel: String = "",
    val slots: List<PickerSlot> = List(Slots.COUNT) { index -> PickerSlot(index, null, null) },
)

sealed interface SlotPickerEvent {
    data object Assigned : SlotPickerEvent
}

@HiltViewModel
class SlotPickerViewModel @Inject constructor(
    repository: InstalledAppsRepository,
    private val settings: SettingsStore,
) : ViewModel() {
    private val packageName = MutableStateFlow<String?>(null)

    private val _events = Channel<SlotPickerEvent>(Channel.BUFFERED)
    val events: Flow<SlotPickerEvent> = _events.receiveAsFlow()

    val state: StateFlow<SlotPickerUiState> =
        combine(packageName, repository.entries, settings.slots) { pkg, entries, slots ->
            val byPackage = entries.associateBy { it.packageName }
            SlotPickerUiState(
                appLabel = entries.firstOrNull { it.packageName == pkg }?.label ?: pkg.orEmpty(),
                slots = slots.mapIndexed { index, occupant ->
                    PickerSlot(
                        index = index,
                        packageName = occupant,
                        label = occupant?.let { byPackage[it]?.label },
                    )
                },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, SlotPickerUiState())

    fun bind(packageName: String) {
        this.packageName.value = packageName
    }

    fun assign(index: Int) {
        val pkg = packageName.value ?: return
        viewModelScope.launch {
            settings.assignSlot(index, pkg)
            _events.send(SlotPickerEvent.Assigned)
        }
    }
}
