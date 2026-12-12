package com.crowleysimon.launcher.ui.screens.settings

import android.view.KeyEvent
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.IconShape
import kotlin.math.roundToInt
import com.crowleysimon.launcher.ui.LocalAppController
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.HardwareKey
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen

@Composable
fun SettingsScreen(
    navigator: Navigator,
    viewModel: SettingsViewModel = hiltViewModel(),
    controller: AppController? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.OpenHiddenApps -> navigator.push(Screen.HiddenApps)
                SettingsEvent.OpenNotificationFilter -> navigator.push(Screen.NotificationFilter)
                SettingsEvent.OpenNotificationLog -> navigator.push(Screen.NotificationLog)
            }
        }
    }

    SettingsContent(
        state = state,
        onActivate = viewModel::activate,
        onCycleStyle = viewModel::cycleHintBarStyle,
        onResetStyle = viewModel::resetHintBarStyle,
        onCycleDim = viewModel::cycleWallpaperDim,
        onCycleIconShape = viewModel::cycleIconShape,
        onClose = { navigator.pop() },
        controller = controller,
    )
}

/** Rows are addressed by index: 0 default home, 1 hidden apps, 2 notification filter, 3 notification log, 4 hint bar, 5 wallpaper dim, 6 icon shape. */
private data class SettingsRow(val index: Int, val label: String)

@Composable
fun SettingsContent(
    state: SettingsUiState,
    onActivate: (Int) -> Unit,
    onCycleStyle: (Int) -> Unit,
    onCycleDim: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onResetStyle: () -> Unit = {},
    onCycleIconShape: (Int) -> Unit = {},
    controller: AppController? = null,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val latestSelected by rememberUpdatedState(selected)
    val latestCanReset by rememberUpdatedState(state.canResetHintBarToFamily)
    val latestOnReset by rememberUpdatedState(onResetStyle)

    if (controller != null) {
        val owner = remember { Any() }
        DisposableEffect(controller) {
            controller.setKeyOverride(owner) { key ->
                if (key == HardwareKey.Star && latestSelected == 4 && latestCanReset) {
                    latestOnReset()
                    true
                } else {
                    false
                }
            }
            onDispose { controller.clearKeyOverride(owner) }
        }
    }
    val rows = listOf(
        SettingsRow(0, stringResource(R.string.settings_default_home)),
        SettingsRow(1, stringResource(R.string.settings_hidden_apps)),
        SettingsRow(2, stringResource(R.string.settings_notification_filter)),
        SettingsRow(3, stringResource(R.string.settings_notification_log)),
        SettingsRow(4, stringResource(R.string.settings_hint_bar)),
        SettingsRow(5, stringResource(R.string.settings_wallpaper_dim)),
        SettingsRow(6, stringResource(R.string.settings_icon_shape)),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown &&
                    keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_STAR &&
                    selected == 4 &&
                    state.canResetHintBarToFamily
                ) {
                    onResetStyle()
                    true
                } else {
                    false
                }
            },
    ) {
        ScreenHeader(title = stringResource(R.string.title_settings))
        DpadList(
            items = rows,
            keyOf = { it.index },
            selectedIndex = selected,
            onSelectedIndexChange = { selected = it },
            onConfirm = { row -> onActivate(row.index) },
            numberedItems = rows.size,
            onHorizontal = { direction ->
                when (selected) {
                    4 -> {
                        onCycleStyle(direction)
                        true
                    }

                    5 -> {
                        onCycleDim(direction)
                        true
                    }

                    6 -> {
                        onCycleIconShape(direction)
                        true
                    }

                    else -> false
                }
            },
            modifier = Modifier.weight(1f),
        ) { row, focused ->
            FocusableRow(
                focused = focused,
                shortcutNumber = shortcutNumberFor(row.index),
                hideShortcutSemantics = true,
                onClick = { onActivate(row.index) },
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.numberedSemantics(row.index, row.label),
                    )
                    Text(
                        text = settingsValue(row, state),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        HintBar(
            hints = when (selected) {
                4 -> buildList {
                    add(Hint("◀▶", stringResource(R.string.hint_change), onClick = { onCycleStyle(1) }))
                    if (state.canResetHintBarToFamily) {
                        add(Hint("*", stringResource(R.string.hint_follow_family), onClick = onResetStyle))
                    }
                }

                5 -> listOf(
                    Hint("◀▶", stringResource(R.string.hint_change), onClick = { onCycleDim(1) }),
                )

                6 -> listOf(
                    Hint("◀▶", stringResource(R.string.hint_change), onClick = { onCycleIconShape(1) }),
                )

                else -> emptyList()
            },
        )
    }
}

@Composable
private fun settingsValue(row: SettingsRow, state: SettingsUiState): String = when (row.index) {
    0 -> if (state.roleHeld) {
        stringResource(R.string.settings_default_home_yes)
    } else {
        stringResource(R.string.settings_default_home_no)
    }

    1 -> pluralStringResource(
        R.plurals.hidden_apps_count,
        state.hiddenCount,
        state.hiddenCount,
    )

    2 -> when {
        !state.notificationAccessGranted -> stringResource(R.string.filter_access_needed_settings)
        state.filteredCount == 0 -> stringResource(R.string.filter_off)
        else -> pluralStringResource(
            R.plurals.filtered_apps_count,
            state.filteredCount,
            state.filteredCount,
        )
    }

    3 -> pluralStringResource(
        R.plurals.notification_log_count,
        state.logCount,
        state.logCount,
    )

    4 -> {
        val styleLabel = when (state.hintBarStyle) {
            HintBarStyle.DEFAULT -> stringResource(R.string.hint_style_default)
            HintBarStyle.COMPACT -> stringResource(R.string.hint_style_compact)
            HintBarStyle.OFF -> stringResource(R.string.hint_style_off)
        }
        if (state.hintBarFollowsFamily) {
            stringResource(R.string.hint_style_family, styleLabel)
        } else {
            styleLabel
        }
    }

    5 -> if (state.wallpaperDim <= 0f) {
        stringResource(R.string.dim_off)
    } else {
        stringResource(R.string.dim_percent, (state.wallpaperDim * 100).roundToInt())
    }

    6 -> when (state.iconShape) {
        IconShape.ROUNDED_SQUARE -> stringResource(R.string.icon_shape_rounded_square)
        IconShape.CIRCLE -> stringResource(R.string.icon_shape_circle)
        IconShape.SQUIRCLE -> stringResource(R.string.icon_shape_squircle)
        IconShape.SQUARE -> stringResource(R.string.icon_shape_square)
        IconShape.TEARDROP -> stringResource(R.string.icon_shape_teardrop)
    }

    else -> ""
}
