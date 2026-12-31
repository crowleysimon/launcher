package com.crowleysimon.launcher.ui.screens.log

import android.view.KeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.family.ui.components.ConfirmDialog
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.MutedText
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.components.Softkey
import com.crowleysimon.family.ui.components.SoftkeyBar
import com.crowleysimon.family.ui.icons.FamilyIcons
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.ui.components.AppIcon
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.HardwareKey
import com.crowleysimon.launcher.ui.nav.Navigator

@Composable
fun NotificationLogScreen(
    navigator: Navigator,
    controller: AppController,
    viewModel: NotificationLogViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val hasEntries by rememberUpdatedState(state.items.isNotEmpty())
    val accessGranted by rememberUpdatedState(state.accessGranted)

    val owner = remember { Any() }
    DisposableEffect(owner) {
        controller.setKeyOverride(owner) { key ->
            if (key == HardwareKey.Star && hasEntries) {
                confirmClear = true
                true
            } else {
                false
            }
        }
        controller.setDpadHandler(owner) { keyCode, firstPress ->
            if (!accessGranted && !hasEntries && firstPress &&
                (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)
            ) {
                viewModel.grant()
                true
            } else {
                false
            }
        }
        onDispose {
            controller.clearKeyOverride(owner)
            controller.clearDpadHandler(owner)
        }
    }

    NotificationLogContent(
        state = state,
        timestamp = viewModel::timestamp,
        iconLoader = viewModel::icon,
        onOpen = viewModel::open,
        onClear = { confirmClear = true },
        onGrant = viewModel::grant,
        onClose = { navigator.pop() },
    )

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_clear_log_title),
            message = stringResource(R.string.confirm_clear_log_message),
            confirmLabel = stringResource(R.string.hint_clear),
            cancelLabel = stringResource(R.string.common_cancel),
            onConfirm = {
                confirmClear = false
                viewModel.clear()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
fun NotificationLogContent(
    state: NotificationLogUiState,
    timestamp: (LogItem) -> String,
    iconLoader: suspend (AppEntry) -> ImageBitmap?,
    onOpen: (LogItem) -> Unit,
    onClear: () -> Unit,
    onGrant: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    // New entries arrive at the top, so follow the focused notification by key
    // instead of leaving the index pointing at a different entry.
    var focusedKey by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.items) {
        val focusedIndex = state.items.indexOfFirst { it.notification.key == focusedKey }
        selected = if (focusedIndex >= 0) {
            focusedIndex
        } else {
            selected.coerceIn(0, maxOf(0, state.items.lastIndex))
        }
        focusedKey = state.items.getOrNull(selected)?.notification?.key.orEmpty()
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.title_notification_log),
            subtitle = stringResource(R.string.title_notification_log_subtitle),
        )
        state.launchError?.let { label ->
            MutedText(
                text = stringResource(R.string.error_launch_failed, label),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        when {
            state.items.isNotEmpty() -> DpadList(
                items = state.items,
                keyOf = { it.notification.key },
                selectedIndex = selected,
                onSelectedIndexChange = { index ->
                    selected = index
                    focusedKey = state.items.getOrNull(index)?.notification?.key.orEmpty()
                },
                onConfirm = onOpen,
                modifier = Modifier.weight(1f),
            ) { item, focused ->
                LogRow(
                    item = item,
                    focused = focused,
                    timestamp = timestamp(item),
                    iconLoader = iconLoader,
                    onClick = { onOpen(item) },
                )
            }

            state.accessGranted -> EmptyState(
                title = stringResource(R.string.log_empty),
                icon = FamilyIcons.Bell,
                modifier = Modifier.weight(1f),
            )

            else -> Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.log_access_needed),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.log_access_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SoftkeyBar(
            center = when {
                state.items.isNotEmpty() -> Softkey("*", stringResource(R.string.hint_clear), onClick = onClear)
                !state.accessGranted -> Softkey("OK", stringResource(R.string.hint_grant), onClick = onGrant)
                else -> null
            },
        )
    }
}

@Composable
private fun LogRow(
    item: LogItem,
    focused: Boolean,
    timestamp: String,
    iconLoader: suspend (AppEntry) -> ImageBitmap?,
    onClick: () -> Unit,
) {
    val icon by produceState<ImageBitmap?>(
        initialValue = null,
        item.entry?.stableId,
        item.entry?.versionCode,
        item.entry?.lastUpdateTime,
        item.entry?.iconRevision,
    ) {
        value = item.entry?.let { iconLoader(it) }
    }

    FocusableRow(focused = focused, onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(icon = icon, label = item.appLabel, size = 32.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.notification.title ?: item.appLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                item.notification.text?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "${item.appLabel} · $timestamp",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
