package com.crowleysimon.launcher.ui.screens.rename

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.coerceIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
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

data class RenameUiState(
    val packageName: String = "",
    val installedLabel: String = "",
    val text: String = "",
    /** Where the field's caret sits in [text], selecting the prefill when seeded. */
    val selection: TextRange = TextRange.Zero,
    val renamed: Boolean = false,
)

sealed interface RenameEvent {
    data object Saved : RenameEvent
}

/**
 * Renaming one app. Saving an empty name (or the installed name) clears the
 * custom label, so “Reset name” and clearing the field are the same thing.
 */
@HiltViewModel
class RenameViewModel @Inject constructor(
    private val repository: InstalledAppsRepository,
    private val settings: SettingsStore,
) : ViewModel() {
    private val packageName = MutableStateFlow<String?>(null)
    private val text = MutableStateFlow("")
    private val selection = MutableStateFlow(TextRange.Zero)

    private val _events = Channel<RenameEvent>(Channel.BUFFERED)
    val events: Flow<RenameEvent> = _events.receiveAsFlow()

    val state: StateFlow<RenameUiState> =
        combine(packageName, text, selection, repository.entries) { pkg, typed, selected, entries ->
            val entry = InstalledAppsRepository.resolve(entries, pkg.orEmpty())
            RenameUiState(
                packageName = entry?.packageName ?: pkg.orEmpty(),
                installedLabel = entry?.installedLabel ?: pkg.orEmpty(),
                text = typed,
                selection = selected,
                renamed = entry != null && entry.label != entry.installedLabel,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, RenameUiState())

    fun bind(packageName: String) {
        this.packageName.value = packageName
        val label = repository.entry(packageName)?.label ?: packageName
        text.value = label
        // Select the whole prefill so the first key the IME delivers replaces
        // the old name instead of splicing into it: a keypad-only handset has
        // no visible caret to aim.
        selection.value = TextRange(0, label.length)
    }

    fun onTextChange(value: String) {
        text.value = value.take(MAX_LENGTH)
    }

    fun onSelectionChange(value: TextRange) {
        // A paste can arrive longer than the cap, which clips the text it
        // selected; keep the caret inside what is left.
        selection.value = value.coerceIn(0, text.value.length)
    }

    private var saving = false

    fun save() {
        val pkg = packageName.value ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                val trimmed = text.value.trim()
                val installed = repository.entry(pkg)?.installedLabel ?: ""
                val actualPackage = repository.entry(pkg)?.packageName ?: pkg
                if (trimmed.isEmpty() || trimmed == installed) {
                    settings.clearLabel(actualPackage)
                } else {
                    settings.setLabel(actualPackage, trimmed)
                }
                _events.send(RenameEvent.Saved)
            } finally {
                saving = false
            }
        }
    }

    private companion object {
        /** Short enough for a tile and a T9 query. */
        const val MAX_LENGTH = 24
    }
}
