package com.crowleysimon.launcher.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.Keycap
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.components.Softkey
import com.crowleysimon.family.ui.components.SoftkeyBar
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor
import com.crowleysimon.family.ui.theme.FamilyTheme
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.CatalogueStatus
import com.crowleysimon.launcher.ui.components.AppGrid
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.HardwareKey
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import com.crowleysimon.launcher.ui.theme.HomePalette

@Composable
fun HomeScreen(
    navigator: Navigator,
    controller: AppController,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var focusedIndex by rememberSaveable { mutableIntStateOf(0) }
    val owner = remember { Any() }

    val activate: (Int) -> Unit = { index ->
        val slot = state.slots.getOrNull(index)
        if (slot != null) {
            when {
                slot.entry != null -> viewModel.launchSlot(index)
                slot.assignedPackage == null && state.catalogueStatus == CatalogueStatus.ErrorNoCache ->
                    viewModel.retryCatalogue()
                slot.assignedPackage == null && state.seedingComplete &&
                    (state.catalogueStatus == CatalogueStatus.SuccessEmpty ||
                        state.catalogueStatus == CatalogueStatus.SuccessNonEmpty) ->
                    navigator.push(Screen.AllApps(assignSlot = index + 1))
            }
        }
    }
    val latestActivate by rememberUpdatedState(activate)
    val openMore: () -> Unit = {
        val entry = state.slots.getOrNull(focusedIndex)?.entry
        if (entry != null) {
            navigator.push(Screen.HomeMenu(entry.stableId, entry.label))
        } else {
            // No app to act on: `*` keeps the old direct route to Settings.
            navigator.push(Screen.Settings)
        }
    }
    val latestOpenMore by rememberUpdatedState(openMore)

    DisposableEffect(owner) {
        controller.setDpadHandler(owner) { keyCode, firstPress ->
            when {
                keyCode in DIRECTION_KEYS -> {
                    // Deliberately NOT guarded on firstPress: guideline 1 says
                    // directions act on every repeat so holding one keeps
                    // scrolling, and KeyRepeat's own KDoc says do not guard
                    // them. Guarding here made a held direction move the grid
                    // exactly once, on the launcher's primary screen.
                    focusedIndex = GridMovement.move(focusedIndex, keyCode)
                    true
                }

                GridMovement.isActivate(keyCode) -> {
                    if (firstPress) latestActivate(focusedIndex)
                    true
                }

                else -> false
            }
        }
        controller.setDigitHandler(owner) { digit ->
            when {
                digit in 1..9 -> {
                    focusedIndex = digit - 1
                    latestActivate(digit - 1)
                    true
                }

                digit == 0 -> {
                    navigator.push(Screen.NotificationLog)
                    true
                }

                else -> false
            }
        }
        controller.setKeyOverride(owner) { key ->
            when (key) {
                HardwareKey.Call -> {
                    viewModel.openDialer()
                    true
                }

                HardwareKey.Star -> {
                    latestOpenMore()
                    true
                }

                else -> false
            }
        }
        onDispose {
            controller.clearDpadHandler(owner)
            controller.clearDigitHandler(owner)
            controller.clearKeyOverride(owner)
        }
    }

    HomeContent(
        state = state,
        focusedIndex = focusedIndex,
        iconLoader = viewModel::icon,
        onFocusChange = { focusedIndex = it },
        onActivate = { latestActivate(it) },
        onLongPress = { index ->
            state.slots.getOrNull(index)?.entry?.let { entry ->
                navigator.push(Screen.AppActions(entry.stableId))
            }
        },
        onOpenAllApps = { navigator.push(Screen.AllApps()) },
        onOpenSettings = openMore,
        onOpenDialer = viewModel::openDialer,
        onOpenLog = { navigator.push(Screen.NotificationLog) },
        onRetry = viewModel::retryCatalogue,
    )
}

@Composable
fun HomeContent(
    state: HomeUiState,
    focusedIndex: Int,
    iconLoader: suspend (AppEntry) -> ImageBitmap?,
    onFocusChange: (Int) -> Unit,
    onActivate: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    onOpenAllApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDialer: () -> Unit,
    onOpenLog: () -> Unit,
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val compact = maxWidth < COMPACT_HINTS_BELOW
        Column(modifier = Modifier.fillMaxSize()) {
        state.glanceStatus?.takeIf { it.isNotBlank() }?.let { statusText ->
            GlanceStatusStrip(text = statusText)
        }
        Box(modifier = Modifier.weight(1f)) {
            AppGrid(
                slots = state.slots,
                focusedIndex = focusedIndex,
                iconLoader = iconLoader,
                onFocusChange = onFocusChange,
                onActivate = onActivate,
                onLongPress = onLongPress,
                seedingComplete = state.seedingComplete &&
                    state.catalogueStatus != CatalogueStatus.ErrorNoCache,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
            )
        }
        if (state.catalogueStatus == CatalogueStatus.ErrorNoCache) {
            Text(
                text = "Apps unavailable. Check installed profiles or retry.",
                style = MaterialTheme.typography.bodyMedium,
                color = HomePalette.OnWallpaper,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        } else if (state.catalogueStatus == CatalogueStatus.Loading && !compact) {
            Text(
                text = "Loading apps…",
                style = MaterialTheme.typography.bodyMedium,
                color = HomePalette.OnWallpaper,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        state.launchError?.let { error ->
            Text(
                text = stringResource(R.string.error_launch_failed, error.label),
                style = MaterialTheme.typography.bodySmall,
                color = HomePalette.MutedOnWallpaper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        if (state.dialerFailed) {
            Text(
                text = stringResource(R.string.error_dialer_failed),
                style = MaterialTheme.typography.bodySmall,
                color = HomePalette.MutedOnWallpaper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        if (state.filteredCount > 0) {
            FilteredLogStrip(
                count = state.filteredCount,
                onClick = onOpenLog,
            )
        }
        SoftkeyBar(
            left = if (state.catalogueStatus == CatalogueStatus.ErrorNoCache) {
                Softkey(key = "OK", label = "Retry catalogue", onClick = onRetry)
            } else {
                Softkey(
                    key = "Call",
                    label = stringResource(R.string.hint_dialer),
                    onClick = onOpenDialer,
                )
            },
            center = Softkey(
                key = "*",
                label = stringResource(R.string.hint_more),
                onClick = onOpenSettings,
            ),
            right = Softkey(
                key = "#",
                label = stringResource(R.string.hint_all_apps),
                onClick = onOpenAllApps,
            ),
        )
        }
    }
}

@Composable
private fun GlanceStatusStrip(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .focusProperties { canFocus = false }
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("home-glance-status"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = HomePalette.OnWallpaper,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .background(
                    color = Color.Black.copy(alpha = GLANCE_SCRIM_ALPHA),
                    shape = RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun FilteredLogStrip(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FamilyTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .focusProperties { canFocus = false }
            .background(colors.surfaceSubtle)
            .clickable(onClick = onClick)
            .testTag("home-filtered-strip"),
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Keycap(label = "0", compact = true)
            Text(
                text = stringResource(R.string.home_filtered_hint, count),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val GLANCE_SCRIM_ALPHA = 0.45f

private enum class HomeMenuAction { Actions, Settings }

private data class HomeMenuRow(val action: HomeMenuAction, val label: String)

@Composable
fun HomeMenuScreen(navigator: Navigator) {
    val screen = navigator.current as? Screen.HomeMenu ?: return

    HomeMenuContent(
        label = screen.label,
        onActions = { navigator.push(Screen.AppActions(screen.packageName)) },
        onSettings = { navigator.push(Screen.Settings) },
        onBack = { navigator.pop() },
    )
}

@Composable
private fun HomeMenuContent(
    label: String,
    onActions: () -> Unit,
    onSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val rows = listOf(
        HomeMenuRow(
            action = HomeMenuAction.Actions,
            label = stringResource(R.string.home_menu_actions, label),
        ),
        HomeMenuRow(
            action = HomeMenuAction.Settings,
            label = stringResource(R.string.home_menu_settings),
        ),
    )
    val activate: (HomeMenuRow) -> Unit = { row ->
        when (row.action) {
            HomeMenuAction.Actions -> onActions()
            HomeMenuAction.Settings -> onSettings()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.title_home_menu))
        DpadList(
            items = rows,
            keyOf = { it.action },
            selectedIndex = selected,
            onSelectedIndexChange = { selected = it },
            onConfirm = activate,
            numberedItems = rows.size,
            modifier = Modifier.weight(1f),
        ) { row, focused ->
            val index = rows.indexOf(row)
            FocusableRow(
                focused = focused,
                shortcutNumber = shortcutNumberFor(index),
                hideShortcutSemantics = true,
                onClick = { activate(row) },
            ) {
                Text(
                    text = row.label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .numberedSemantics(index, row.label),
                )
            }
        }
        SoftkeyBar()
    }
}

private val COMPACT_HINTS_BELOW = 240.dp

private val DIRECTION_KEYS = setOf(
    android.view.KeyEvent.KEYCODE_DPAD_UP,
    android.view.KeyEvent.KEYCODE_DPAD_DOWN,
    android.view.KeyEvent.KEYCODE_DPAD_LEFT,
    android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
)
