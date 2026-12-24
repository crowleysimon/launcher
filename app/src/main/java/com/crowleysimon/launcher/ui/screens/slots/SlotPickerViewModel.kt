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

/** Older field names remain for restoration; their values are profile/component stable IDs. */
data class PickerSlot(val index: Int, val packageName: String?, val label: String?)

data class SlotPickerUiState(
    val appLabel: String = "",
    val slots: List<PickerSlot> = List(Slots.COUNT) { index -> PickerSlot(index, null, null) },
)

sealed interface SlotPickerEvent { data object Assigned : SlotPickerEvent }

@HiltViewModel
class SlotPickerViewModel @Inject constructor(
    repository: InstalledAppsRepository,
    private val settings: SettingsStore,
) : ViewModel() {
    private val packageName = MutableStateFlow<String?>(null)
    private val _events = Channel<SlotPickerEvent>(Channel.BUFFERED)
    val events: Flow<SlotPickerEvent> = _events.receiveAsFlow()

    val state: StateFlow<SlotPickerUiState> =
        combine(packageName, repository.entries, settings.slots) { reference, entries, slots ->
            SlotPickerUiState(
                appLabel = InstalledAppsRepository.resolve(entries, reference.orEmpty())?.label
                    ?: reference.orEmpty(),
                slots = slots.mapIndexed { index, occupant ->
                    PickerSlot(
                        index = index,
                        packageName = occupant,
                        label = occupant?.let { InstalledAppsRepository.resolve(entries, it)?.label },
                    )
                },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, SlotPickerUiState())

    fun bind(packageName: String) {
        this.packageName.value = packageName
    }

    fun assign(index: Int) {
        val stableId = packageName.value ?: return
        viewModelScope.launch {
            settings.assignSlot(index, stableId)
            _events.send(SlotPickerEvent.Assigned)
        }
    }
}
