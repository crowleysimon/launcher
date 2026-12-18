package com.crowleysimon.launcher.ui.screens.slots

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
fun SlotPickerScreen(
    navigator: Navigator,
    controller: AppController,
    viewModel: SlotPickerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val screen = navigator.current as? Screen.SlotPicker

    LaunchedEffect(screen?.packageName) {
        screen?.let { viewModel.bind(it.packageName) }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SlotPickerEvent.Assigned -> navigator.popUntil {
                    it is Screen.AllApps && it.assignSlot == null
                }
            }
        }
    }

    SlotPickerContent(
        state = state,
        onAssign = viewModel::assign,
        onBack = { navigator.pop() },
    )
}

@Composable
fun SlotPickerContent(
    state: SlotPickerUiState,
    onAssign: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.action_assign_slot),
            subtitle = state.appLabel,
        )
        DpadList(
            items = state.slots,
            keyOf = { it.index },
            selectedIndex = selected,
            onSelectedIndexChange = { selected = it },
            onConfirm = { slot -> onAssign(slot.index) },
            numberedItems = state.slots.size,
            modifier = Modifier.weight(1f),
        ) { slot, focused ->
            val occupant = slot.label ?: stringResource(R.string.slot_empty)
            FocusableRow(
                focused = focused,
                shortcutNumber = shortcutNumberFor(slot.index),
                hideShortcutSemantics = true,
                onClick = { onAssign(slot.index) },
            ) {
                Text(
                    text = occupant,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .numberedSemantics(slot.index, occupant),
                )
            }
        }
        HintBar(hints = emptyList())
    }
}
