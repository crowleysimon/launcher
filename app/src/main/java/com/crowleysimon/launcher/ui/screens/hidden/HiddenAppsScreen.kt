package com.crowleysimon.launcher.ui.screens.hidden

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.components.Softkey
import com.crowleysimon.family.ui.components.SoftkeyBar
import com.crowleysimon.family.ui.icons.FamilyIcons
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.IconLoader
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.ui.components.AppRow
import com.crowleysimon.launcher.ui.nav.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HiddenAppsUiState(val apps: List<AppEntry> = emptyList())

@HiltViewModel
class HiddenAppsViewModel @Inject constructor(
    repository: InstalledAppsRepository,
    private val settings: SettingsStore,
    private val iconLoader: IconLoader,
) : ViewModel() {
    val state: StateFlow<HiddenAppsUiState> =
        combine(repository.entries, settings.hidden) { entries, hidden ->
            HiddenAppsUiState(apps = entries.filter { it.packageName in hidden })
        }.stateIn(viewModelScope, SharingStarted.Eagerly, HiddenAppsUiState())

    suspend fun icon(entry: AppEntry): ImageBitmap? =
        iconLoader.icon(entry.packageName, entry.versionCode)

    fun unhide(packageName: String) {
        viewModelScope.launch { settings.unhide(packageName) }
    }
}

@Composable
fun HiddenAppsScreen(
    navigator: Navigator,
    viewModel: HiddenAppsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    HiddenAppsContent(
        state = state,
        iconLoader = viewModel::icon,
        onUnhide = { viewModel.unhide(it.packageName) },
        onClose = { navigator.pop() },
    )
}

@Composable
fun HiddenAppsContent(
    state: HiddenAppsUiState,
    iconLoader: suspend (AppEntry) -> ImageBitmap?,
    onUnhide: (AppEntry) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.apps.size) {
        // Clamp; an empty list must clamp to 0, never to lastIndex (-1).
        selected = selected.coerceIn(0, maxOf(0, state.apps.lastIndex))
    }
    val focusedEntry = state.apps.getOrNull(selected)

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.title_hidden_apps),
            subtitle = pluralStringResource(
                R.plurals.hidden_apps_count,
                state.apps.size,
                state.apps.size,
            ),
        )
        if (state.apps.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.hidden_empty),
                icon = FamilyIcons.Close,
                modifier = Modifier.weight(1f),
            )
        } else {
            DpadList(
                items = state.apps,
                keyOf = { it.packageName },
                selectedIndex = selected,
                onSelectedIndexChange = { selected = it },
                onConfirm = onUnhide,
                modifier = Modifier.weight(1f),
            ) { entry, focused ->
                AppRow(
                    entry = entry,
                    pinnedSlot = null,
                    focused = focused,
                    iconLoader = iconLoader,
                    onClick = { onUnhide(entry) },
                )
            }
        }
        SoftkeyBar(
            center = if (state.apps.isNotEmpty()) {
                Softkey(
                    key = "OK",
                    label = stringResource(R.string.hint_unhide),
                    onClick = focusedEntry?.let { entry -> { onUnhide(entry) } },
                )
            } else null,
        )
    }
}
