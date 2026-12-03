package com.crowleysimon.launcher.ui.screens.filter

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
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.ui.components.AppRow
import com.crowleysimon.launcher.ui.components.QueryStrip
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator

/** One list item: the access row first, then every installed app. */
sealed interface FilterItem {
    data object Access : FilterItem

    data class App(val app: FilterApp) : FilterItem
}

@Composable
fun NotificationFilterScreen(
    navigator: Navigator,
    viewModel: NotificationFilterViewModel = hiltViewModel(),
) {
    val controller = remember(navigator) { AppController(navigator) }
    NotificationFilterScreen(navigator, controller, viewModel)
}

@Composable
fun NotificationFilterScreen(
    navigator: Navigator,
    controller: AppController,
    viewModel: NotificationFilterViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val owner = remember { Any() }
    val activity = LocalActivity.current

    DisposableEffect(owner) {
        controller.setDigitHandler(owner) { digit ->
            viewModel.onDigit(digit)
            true
        }
        onDispose {
            controller.clearDigitHandler(owner)
            // An activity recreation disposes the tree too; keep the search
            // for the restored screen, and only a real leave clears it.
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

    NotificationFilterContent(
        state = state,
        iconLoader = viewModel::icon,
        onToggle = viewModel::toggle,
        onGrant = viewModel::grant,
        onErase = onBack,
        onClose = { navigator.pop() },
    )
}

@Composable
fun NotificationFilterContent(
    state: NotificationFilterUiState,
    iconLoader: suspend (AppEntry) -> ImageBitmap?,
    onToggle: (String) -> Unit,
    onGrant: () -> Unit,
    onClose: () -> Unit,
    onErase: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    // Track the focused row by identity, not position: filtering re-sorts the
    // list, so a bare index would point at a different app after a toggle.
    var focusedKey by rememberSaveable { mutableStateOf("") }
    var lastQuery by rememberSaveable { mutableStateOf(state.query) }
    val items = listOf(FilterItem.Access) + state.apps.map(FilterItem::App)
    val filteredCount = state.apps.count { it.filtered }
    val keyOf: (FilterItem) -> String = { item ->
        when (item) {
            FilterItem.Access -> "access"
            is FilterItem.App -> item.app.entry.packageName
        }
    }
    LaunchedEffect(items, state.query) {
        if (state.query != lastQuery) {
            // A new search starts at its first result, which is the row OK
            // should act on; the access row stays above at index 0.
            lastQuery = state.query
            focusedKey = ""
            selected = if (state.apps.isEmpty()) 0 else 1
        }
        val focusedIndex = items.indexOfFirst { keyOf(it) == focusedKey }
        selected = if (focusedIndex >= 0) {
            focusedIndex
        } else {
            selected.coerceIn(0, maxOf(0, items.lastIndex))
        }
        focusedKey = items.getOrNull(selected)?.let(keyOf).orEmpty()
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.title_notification_filter),
            subtitle = if (filteredCount > 0) {
                stringResource(R.string.filter_header_filtered, filteredCount)
            } else {
                pluralStringResource(
                    R.plurals.filtered_apps_count,
                    state.apps.size,
                    state.apps.size,
                )
            },
        )
        QueryStrip(
            query = state.query,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        DpadList(
            items = items,
            keyOf = keyOf,
            selectedIndex = selected,
            onSelectedIndexChange = { index ->
                selected = index
                focusedKey = items.getOrNull(index)?.let(keyOf).orEmpty()
            },
            onConfirm = { item ->
                when (item) {
                    FilterItem.Access -> onGrant()
                    is FilterItem.App -> onToggle(item.app.entry.packageName)
                }
            },
            modifier = Modifier.weight(1f),
        ) { item, focused ->
            when (item) {
                FilterItem.Access -> FocusableRow(focused = focused, onClick = onGrant) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(
                            text = stringResource(R.string.filter_access_title),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = if (state.accessGranted) {
                                stringResource(R.string.filter_access_granted)
                            } else {
                                stringResource(R.string.filter_access_needed)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!state.accessGranted) {
                            Text(
                                text = stringResource(R.string.filter_access_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                is FilterItem.App -> AppRow(
                    entry = item.app.entry,
                    pinnedSlot = null,
                    focused = focused,
                    iconLoader = iconLoader,
                    onClick = { onToggle(item.app.entry.packageName) },
                    stateLabel = if (item.app.filtered) {
                        stringResource(R.string.filter_state_filtered)
                    } else {
                        null
                    },
                )
            }
        }
        HintBar(
            hints = if (state.query.isEmpty()) {
                emptyList()
            } else {
                listOf(
                    Hint(
                        key = "Back",
                        label = stringResource(R.string.hint_erase),
                        onClick = onErase,
                    ),
                )
            },
        )
    }
}
