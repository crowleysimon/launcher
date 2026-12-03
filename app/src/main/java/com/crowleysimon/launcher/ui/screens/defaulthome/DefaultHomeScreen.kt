package com.crowleysimon.launcher.ui.screens.defaulthome

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.ui.HomeRole
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.openHomeSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
class DefaultHomeViewModel @Inject constructor(
    private val role: HomeRole,
    private val launcher: AppLauncher,
) : ViewModel() {
    fun requestRole() {
        viewModelScope.launch {
            // The role dialog must come from the activity so the permission
            // controller can identify this package. The activity observes its
            // result; on cancel it opens Home settings. Missing a dialog, the
            // fallbacks here keep OK from silently doing nothing.
            val launched = role.canRequest() &&
                role.requestIntent()?.let(launcher::launchRoleRequest) == true
            if (launched) return@launch

            launcher.openHomeSettings()
        }
    }

    fun openSettings() {
        launcher.openHomeSettings()
    }
}

// Kept for the uniform screen signature; the focused row list owns the keys now.
@Suppress("UNUSED_PARAMETER")
@Composable
fun DefaultHomeScreen(
    navigator: Navigator,
    controller: AppController,
    viewModel: DefaultHomeViewModel = hiltViewModel(),
) {
    DefaultHomeContent(
        onChoose = viewModel::requestRole,
        onLater = { navigator.pop() },
        onOpenSettings = viewModel::openSettings,
    )
}

private data class DefaultHomeAction(
    val label: String,
    val onClick: () -> Unit,
)

@Composable
fun DefaultHomeContent(
    onChoose: () -> Unit,
    onLater: () -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val actions = listOf(
        DefaultHomeAction(stringResource(R.string.default_home_choose), onChoose),
        DefaultHomeAction(stringResource(R.string.default_home_not_now), onLater),
        DefaultHomeAction(stringResource(R.string.default_home_settings), onOpenSettings),
    )

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.default_home_title))
        Text(
            text = stringResource(
                R.string.default_home_body,
                stringResource(R.string.app_name),
            ),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        DpadList(
            items = actions,
            keyOf = { it.label },
            selectedIndex = selected,
            onSelectedIndexChange = { selected = it },
            onConfirm = { it.onClick() },
            modifier = Modifier.weight(1f),
        ) { action, focused ->
            FocusableRow(focused = focused, onClick = action.onClick) {
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        HintBar(hints = emptyList())
    }
}
