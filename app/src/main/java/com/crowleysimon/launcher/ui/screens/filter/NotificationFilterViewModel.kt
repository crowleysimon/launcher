package com.crowleysimon.launcher.ui.screens.filter

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.apps.AppMatcher
import com.crowleysimon.launcher.apps.IconLoader
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.ui.NotificationAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal const val NOTIFICATION_FILTER_QUERY_KEY = "notification-filter.query"

data class FilterApp(val entry: AppEntry, val filtered: Boolean)

data class NotificationFilterUiState(
    val accessGranted: Boolean = false,
    val apps: List<FilterApp> = emptyList(),
    val query: String = "",
)

@HiltViewModel
class NotificationFilterViewModel @Inject constructor(
    repository: InstalledAppsRepository,
    private val settings: SettingsStore,
    private val access: NotificationAccess,
    private val launcher: AppLauncher,
    private val iconLoader: IconLoader,
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val query = MutableStateFlow(
        savedState.get<String>(NOTIFICATION_FILTER_QUERY_KEY).orEmpty(),
    )

    val state: StateFlow<NotificationFilterUiState> =
        combine(
            repository.entries,
            settings.filtered,
            access.granted,
            query,
        ) { entries, filtered, granted, digits ->
            NotificationFilterUiState(
                accessGranted = granted,
                // Keep filtered apps in view so a just-changed filter can be
                // reviewed or undone without scrolling through the full list.
                apps = entries
                    .filter { AppMatcher.matches(it.label, digits) }
                    .map { FilterApp(it, filtered = it.packageName in filtered) }
                    .sortedByDescending { it.filtered },
                query = digits,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, NotificationFilterUiState())

    suspend fun icon(entry: AppEntry): ImageBitmap? =
        iconLoader.icon(entry.packageName, entry.versionCode)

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

    /** Called when the screen leaves the composition; a search is transient. */
    fun onScreenDisposed() {
        setQuery("")
    }

    private fun setQuery(value: String) {
        query.value = value
        savedState[NOTIFICATION_FILTER_QUERY_KEY] = value
    }

    fun toggle(packageName: String) {
        viewModelScope.launch {
            settings.toggleFilter(packageName)
        }
    }

    fun grant() {
        viewModelScope.launch {
            access.settingsIntent()?.let(launcher::launchIntent)
        }
    }

    private companion object {
        const val MAX_QUERY = 16
    }
}
