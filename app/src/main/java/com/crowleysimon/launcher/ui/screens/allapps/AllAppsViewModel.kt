package com.crowleysimon.launcher.ui.screens.allapps

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.apps.CatalogueStatus
import com.crowleysimon.launcher.apps.AppMatcher
import com.crowleysimon.launcher.apps.IconLoader
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.ui.LaunchError
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal const val ALL_APPS_QUERY_KEY = "allapps.query"

/**
 * All-apps search: digits always extend the T9 query (deliberate exception to
 * the numbered-menu rule — the digits are the text entry here), results come
 * from the catalogue minus hidden apps, and [setAssignSlot] turns confirm into
 * a pin assignment instead of a launch.
 */
@HiltViewModel
class AllAppsViewModel @Inject constructor(
    private val repository: InstalledAppsRepository,
    private val settings: SettingsStore,
    private val launcher: AppLauncher,
    private val iconLoader: IconLoader,
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val query = MutableStateFlow(savedState.get<String>(ALL_APPS_QUERY_KEY).orEmpty())
    private val assignSlot = MutableStateFlow<Int?>(null)
    private val assignedSlot = MutableStateFlow<Int?>(null)
    private val launchError = MutableStateFlow<LaunchError?>(null)
    private val focused = MutableStateFlow<String?>(null)
    private var errorJob: Job? = null
    private var preserveQueryOnDispose = false

    private data class Chrome(
        val hiddenCount: Int,
        val pinnedSlots: Map<String, Int>,
        val assignSlot: Int?,
        val assignedSlot: Int?,
        val launchError: LaunchError?,
    )

    private val results: StateFlow<List<AppEntry>> =
        combine(repository.entries, settings.hidden, query) { entries, hidden, digits ->
            AppMatcher.filter(entries, digits, hidden)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val chrome: StateFlow<Chrome> =
        combine(
            settings.hidden,
            settings.slots,
            assignSlot,
            assignedSlot,
            launchError,
        ) { hidden, slots, assign, assigned, error ->
            Chrome(
                hiddenCount = hidden.size,
                pinnedSlots = slots.mapIndexedNotNull { index, packageName ->
                    packageName?.let { it to index + 1 }
                }.toMap(),
                assignSlot = assign,
                assignedSlot = assigned,
                launchError = error,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            Chrome(0, emptyMap(), null, null, null),
        )

    @OptIn(FlowPreview::class)
    val state: StateFlow<AllAppsUiState> =
        combine(results, query, chrome, focused, repository.snapshot) { entries, digits, chrome, focusedId, snapshot ->
            AllAppsUiState(
                query = digits,
                results = entries,
                hiddenCount = chrome.hiddenCount,
                pinnedSlots = chrome.pinnedSlots,
                focusedPackage = focusedId,
                assignSlot = chrome.assignSlot,
                assignedSlot = chrome.assignedSlot,
                launchError = chrome.launchError,
                catalogueStatus = snapshot.status,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, AllAppsUiState())

    suspend fun icon(entry: AppEntry): ImageBitmap? = iconLoader.icon(entry)

    fun onDigit(digit: Int) {
        require(digit in 0..9) { "not a T9 digit: $digit" }
        val current = query.value
        if (current.length < MAX_QUERY) setQuery(current + digit)
    }

    /** Erases one digit; false means the screen should pop. */
    fun onBack(): Boolean {
        val current = query.value
        if (current.isEmpty()) return false
        setQuery(current.dropLast(1))
        return true
    }

    fun clearQuery() {
        setQuery("")
    }

    /** The next dispose is a return to this screen (actions/picker), not a pop. */
    fun keepQueryForReturn() {
        preserveQueryOnDispose = true
    }

    /** Called when the screen leaves the composition; clears unless preserved. */
    fun onScreenDisposed() {
        if (preserveQueryOnDispose) {
            preserveQueryOnDispose = false
        } else {
            setQuery("")
        }
    }

    fun setFocused(packageName: String?) {
        focused.value = packageName
    }

    fun setAssignSlot(slot: Int?) {
        assignSlot.value = slot
    }

    fun dismissAssigned() {
        assignedSlot.value = null
    }

    fun confirm() {
        val entry = focusedEntry()
        if (entry == null) {
            if (repository.snapshot.value.status == CatalogueStatus.ErrorNoCache) retryCatalogue()
            return
        }
        val slot = assignSlot.value
        if (slot != null) {
            viewModelScope.launch {
                settings.assignSlot(slot - 1, entry.stableId)
                assignedSlot.value = slot
            }
            return
        }
        if (!launcher.launch(entry)) {
            showLaunchError(entry.label)
        }
    }

    private fun focusedEntry(): AppEntry? {
        val current = focused.value
        val candidates = results.value
        return candidates.firstOrNull { it.stableId == current } ?: candidates.firstOrNull()
    }

    fun retryCatalogue() {
        viewModelScope.launch { repository.refresh() }
    }

    private fun setQuery(value: String) {
        query.value = value
        savedState[ALL_APPS_QUERY_KEY] = value
    }

    private fun showLaunchError(label: String) {
        launchError.value = LaunchError(label)
        errorJob?.cancel()
        errorJob = viewModelScope.launch {
            delay(LAUNCH_ERROR_MILLIS)
            launchError.value = null
        }
    }

    private companion object {
        const val MAX_QUERY = 16
        const val LAUNCH_ERROR_MILLIS = 2_500L
    }
}
