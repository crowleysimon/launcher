package com.crowleysimon.launcher.ui.screens.actions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.family.ui.components.ConfirmDialog
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen

@Composable
fun AppActionsScreen(
    navigator: Navigator,
    controller: AppController,
    viewModel: AppActionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val screen = navigator.current as? Screen.AppActions
    var confirmUninstall by rememberSaveable { mutableStateOf(false) }
    var confirmResetName by rememberSaveable { mutableStateOf(false) }
    var confirmHide by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(screen?.packageName) {
        screen?.let { viewModel.bind(it.packageName) }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AppActionsEvent.Pop -> navigator.pop()
                AppActionsEvent.OpenSlotPicker -> navigator.push(
                    Screen.SlotPicker(viewModel.state.value.packageName),
                )

                AppActionsEvent.OpenRename -> navigator.push(
                    Screen.Rename(viewModel.state.value.packageName),
                )

                AppActionsEvent.ConfirmResetName -> confirmResetName = true

                AppActionsEvent.ConfirmHide -> confirmHide = true

                AppActionsEvent.ConfirmUninstall -> confirmUninstall = true
            }
        }
    }

    AppActionsContent(
        state = state,
        onActivate = viewModel::activate,
        onBack = { navigator.pop() },
    )

    if (confirmResetName) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_reset_name_title),
            message = stringResource(R.string.confirm_reset_name_message, state.installedLabel),
            confirmLabel = stringResource(R.string.action_reset_name),
            cancelLabel = stringResource(R.string.common_cancel),
            onConfirm = {
                confirmResetName = false
                viewModel.confirmResetName()
            },
            onDismiss = { confirmResetName = false },
        )
    }

    if (confirmHide) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_hide_title),
            message = stringResource(R.string.confirm_hide_message, state.label),
            confirmLabel = stringResource(R.string.action_hide),
            cancelLabel = stringResource(R.string.common_cancel),
            onConfirm = {
                confirmHide = false
                viewModel.confirmHide()
            },
            onDismiss = { confirmHide = false },
        )
    }

    if (confirmUninstall) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_uninstall_title),
            message = stringResource(R.string.confirm_uninstall_message, state.label),
            confirmLabel = stringResource(R.string.action_uninstall),
            cancelLabel = stringResource(R.string.common_cancel),
            onConfirm = {
                confirmUninstall = false
                viewModel.confirmUninstall()
            },
            onDismiss = { confirmUninstall = false },
        )
    }
}

@Composable
fun AppActionsContent(
    state: AppActionsUiState,
    onActivate: (AppAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.actions.size) {
        // Clamp; an empty list must clamp to 0, never to lastIndex (-1).
        selected = selected.coerceIn(0, maxOf(0, state.actions.lastIndex))
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.title_app_actions),
            subtitle = state.label,
        )
        if (state.actions.isEmpty()) {
            Text(
                text = stringResource(R.string.actions_gone),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
        } else {
            DpadList(
                items = state.actions,
                keyOf = { it.name },
                selectedIndex = selected,
                onSelectedIndexChange = { selected = it },
                onConfirm = onActivate,
                numberedItems = state.actions.size,
                modifier = Modifier.weight(1f),
            ) { action, focused ->
                val index = state.actions.indexOf(action)
                val label = actionLabel(
                    action,
                    state.pinnedSlot,
                    state.notificationAccessGranted,
                )
                FocusableRow(
                    focused = focused,
                    shortcutNumber = shortcutNumberFor(index),
                    hideShortcutSemantics = true,
                    onClick = { onActivate(action) },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .padding(vertical = 8.dp)
                            .numberedSemantics(index, label),
                    )
                }
            }
            if (!state.notificationAccessGranted) {
                Text(
                    text = stringResource(R.string.actions_filter_access_caveat),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        HintBar(hints = emptyList())
    }
}

@Composable
private fun actionLabel(
    action: AppAction,
    pinnedSlot: Int?,
    notificationAccessGranted: Boolean,
): String = when (action) {
    AppAction.AssignSlot -> if (pinnedSlot != null) {
        stringResource(R.string.action_move_to_slot)
    } else {
        stringResource(R.string.action_assign_slot)
    }
    AppAction.RemoveSlot -> stringResource(R.string.action_remove_slot, pinnedSlot ?: 0)
    AppAction.Rename -> stringResource(R.string.action_rename)
    AppAction.ResetName -> stringResource(R.string.action_reset_name)
    AppAction.Hide -> stringResource(R.string.action_hide)
    AppAction.FilterNotifications -> if (notificationAccessGranted) {
        stringResource(R.string.action_filter_notifications)
    } else {
        stringResource(R.string.action_filter_notifications_access_needed)
    }
    AppAction.AllowNotifications -> stringResource(R.string.action_allow_notifications)
    AppAction.AppInfo -> stringResource(R.string.action_app_info)
    AppAction.Uninstall -> stringResource(R.string.action_uninstall)
}
