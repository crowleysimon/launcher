package com.crowleysimon.launcher.ui.screens.allapps

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.MutedText
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.CatalogueStatus
import com.crowleysimon.launcher.ui.components.AppRow
import com.crowleysimon.launcher.ui.components.QueryStrip
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.HardwareKey
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen

@Composable
fun AllAppsScreen(
    navigator: Navigator,
    controller: AppController,
    viewModel: AllAppsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val screen = navigator.current as? Screen.AllApps
    val owner = remember { Any() }
    val activity = LocalActivity.current

    LaunchedEffect(screen?.assignSlot) {
        viewModel.setAssignSlot(screen?.assignSlot)
    }
    LaunchedEffect(state.assignedSlot) {
        if (state.assignedSlot != null) {
            navigator.popToRoot()
            viewModel.dismissAssigned()
        }
    }
    DisposableEffect(owner) {
        controller.setDigitHandler(owner) { digit ->
            viewModel.onDigit(digit)
            true
        }
        controller.setKeyOverride(owner) { key ->
            if (key == HardwareKey.Star) {
                val current = viewModel.state.value
                val entry = current.results.firstOrNull { it.stableId == current.focusedPackage }
                    ?: current.results.firstOrNull()
                if (entry != null) {
                    viewModel.keepQueryForReturn()
                    navigator.push(Screen.AppActions(entry.stableId))
                }
                true
            } else {
                false
            }
        }
        onDispose {
            controller.clearDigitHandler(owner)
            controller.clearKeyOverride(owner)
            // An activity recreation disposes the tree too. Keep the query for
            // the restored screen; only a real leave should clear it.
            if (activity?.isChangingConfigurations != true) {
                viewModel.onScreenDisposed()
            }
        }
    }
    val onBack = {
        if (!viewModel.onBack()) {
            navigator.pop()
        }
    }
    BackHandler(enabled = true, onBack = onBack)

    AllAppsContent(
        state = state,
        iconLoader = viewModel::icon,
        onConfirm = { entry ->
            viewModel.setFocused(entry.stableId)
            viewModel.confirm()
        },
        onErase = onBack,
        onFocusChange = { viewModel.setFocused(it?.stableId) },
        onActions = { entry ->
            viewModel.setFocused(entry.stableId)
            viewModel.keepQueryForReturn()
            navigator.push(Screen.AppActions(entry.stableId))
        },
        onRetry = viewModel::retryCatalogue,
    )
}

@Composable
fun AllAppsContent(
    state: AllAppsUiState,
    iconLoader: suspend (AppEntry) -> ImageBitmap?,
    onConfirm: (AppEntry) -> Unit,
    onErase: () -> Unit,
    onFocusChange: (AppEntry?) -> Unit,
    onActions: (AppEntry) -> Unit,
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    // Track focus by package, not position: a rename re-sorts the results, and
    // an index would then point at a different app.
    var focusedPackage by rememberSaveable { mutableStateOf("") }
    // Reset to the first row only when the query actually changes here: re-entry
    // (Back from actions) must keep the focused row (family focus memory).
    var lastQuery by rememberSaveable { mutableStateOf(state.query) }
    LaunchedEffect(state.query, state.results) {
        if (state.query != lastQuery) {
            selected = 0
            focusedPackage = ""
            lastQuery = state.query
        }
        val focusedIndex = state.results.indexOfFirst { it.stableId == focusedPackage }
        // Clamp; an empty list must clamp to 0, never to lastIndex (-1).
        selected = if (focusedIndex >= 0) {
            focusedIndex
        } else {
            selected.coerceIn(0, maxOf(0, state.results.lastIndex))
        }
        focusedPackage = state.results.getOrNull(selected)?.stableId.orEmpty()
    }
    val focusedEntry = state.results.getOrNull(selected)
    LaunchedEffect(focusedEntry) {
        onFocusChange(focusedEntry)
    }
    val assigning = state.assignSlot != null
    val title = state.assignSlot
        ?.let { slot -> stringResource(R.string.allapps_assign_header, slot) }
        ?: stringResource(R.string.title_all_apps)

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = title,
            subtitle = if (assigning) {
                null
            } else {
                pluralStringResource(
                    R.plurals.allapps_count,
                    state.results.size,
                    state.results.size,
                )
            },
            stacked = assigning,
        )
        QueryStrip(
            query = state.query,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        if (state.results.isEmpty()) {
            val unavailable = state.query.isEmpty() &&
                (state.catalogueStatus == CatalogueStatus.ErrorNoCache ||
                    state.catalogueStatus == CatalogueStatus.ErrorWithCache)
            EmptyState(
                title = when {
                    state.catalogueStatus == CatalogueStatus.Loading && state.query.isEmpty() -> "Loading apps…"
                    unavailable -> "Apps unavailable"
                    else -> stringResource(R.string.allapps_empty)
                },
                subtitle = if (unavailable) {
                    "Couldn't refresh the catalogue. OK retries."
                } else {
                    stringResource(R.string.allapps_empty_hint)
                },
                modifier = Modifier.weight(1f),
            )
        } else {
            DpadList(
                items = state.results,
                keyOf = { it.stableId },
                selectedIndex = selected,
                onSelectedIndexChange = { index ->
                    selected = index
                    focusedPackage = state.results.getOrNull(index)?.stableId.orEmpty()
                },
                onConfirm = onConfirm,
                modifier = Modifier.weight(1f),
            ) { entry, focused ->
                AppRow(
                    entry = entry,
                    pinnedSlot = state.pinnedSlots[entry.stableId],
                    focused = focused,
                    iconLoader = iconLoader,
                    onClick = { onConfirm(entry) },
                )
            }
        }
        state.launchError?.let { error ->
            MutedText(
                text = stringResource(R.string.error_launch_failed, error.label),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        HintBar(
            hints = buildList {
                if (state.catalogueStatus == CatalogueStatus.ErrorNoCache) {
                    add(Hint(key = "OK", label = "Retry catalogue", onClick = onRetry))
                }
                if (state.results.isNotEmpty()) {
                    add(
                        Hint(
                            key = "*",
                            label = stringResource(R.string.hint_actions),
                            onClick = focusedEntry?.let { entry -> { onActions(entry) } },
                        ),
                    )
                }
                if (state.query.isNotEmpty()) {
                    add(
                        Hint(
                            key = "Back",
                            label = stringResource(R.string.hint_erase),
                            onClick = onErase,
                        ),
                    )
                }
            },
        )
    }
}
