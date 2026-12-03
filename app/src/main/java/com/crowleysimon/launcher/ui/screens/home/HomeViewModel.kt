package com.crowleysimon.launcher.ui.screens.home

import androidx.compose.ui.graphics.ImageBitmap
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.apps.IconLoader
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.notifications.NotificationLog
import com.crowleysimon.launcher.settings.DefaultSeeds
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.status.EmptyGlanceStatusRepository
import com.crowleysimon.launcher.status.GlanceStatusRepository
import com.crowleysimon.launcher.ui.LaunchError
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The home grid: nine pins joined to the live catalogue. Seeding runs once on
 * the first non-empty catalogue; missing pins stay assigned and render as
 * placeholders until the app is reinstalled.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: InstalledAppsRepository,
    private val settings: SettingsStore,
    private val launcher: AppLauncher,
    private val iconLoader: IconLoader,
    private val log: NotificationLog,
    private val glanceStatus: GlanceStatusRepository = EmptyGlanceStatusRepository,
) : ViewModel() {
    private val launchError = MutableStateFlow<LaunchError?>(null)
    private val dialerFailed = MutableStateFlow(false)
    private var errorJob: Job? = null

    private data class Transient(
        val launchError: LaunchError?,
        val dialerFailed: Boolean,
        val filteredCount: Int,
        val glanceStatus: String?,
    )

    val state: StateFlow<HomeUiState> =
        combine(
            repository.entries,
            settings.seedState,
            repository.emptyCatalogue,
            combine(launchError, dialerFailed, log.entries, glanceStatus.status) { error, dialer, entries, status ->
                Transient(error, dialer, entries.size, status)
            },
        ) { entries, seed, emptyCatalogue, transient ->
            val byPackage = entries.associateBy { it.packageName }
            HomeUiState(
                slots = seed.slots.mapIndexed { index, packageName ->
                    HomeSlot(
                        index = index,
                        assignedPackage = packageName,
                        entry = packageName?.let(byPackage::get),
                    )
                },
                launchError = transient.launchError,
                dialerFailed = transient.dialerFailed,
                filteredCount = transient.filteredCount,
                // With a settled empty catalogue there is nothing to seed, so
                // empty tiles are safe to offer. Before it settles they are not.
                seedingComplete = seed.seeded ||
                    (emptyCatalogue && entries.isEmpty()),
                glanceStatus = transient.glanceStatus,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState(seedingComplete = false))

    init {
        seedIfNeeded()
    }

    suspend fun icon(entry: AppEntry): ImageBitmap? =
        iconLoader.icon(entry.packageName, entry.versionCode)

    fun launchSlot(index: Int) {
        val entry = state.value.slots.getOrNull(index)?.entry ?: return
        if (!launcher.launch(entry)) {
            showLaunchError(entry.label)
        }
    }

    /** The Call key's home action: open the dialer with no number. */
    fun openDialer() {
        if (!launcher.launchIntent(Intent(Intent.ACTION_DIAL))) {
            dialerFailed.value = true
            errorJob?.cancel()
            errorJob = viewModelScope.launch {
                delay(LAUNCH_ERROR_MILLIS)
                dialerFailed.value = false
            }
        }
    }

    private fun seedIfNeeded() {
        viewModelScope.launch {
            val entries = repository.entries.filter { it.isNotEmpty() }.first()
            val seed = settings.seedState.first()
            if (seed.seeded) return@launch

            val filled = DefaultSeeds.fill(
                current = seed.slots,
                installed = entries.map { it.packageName }.toSet(),
            )
            settings.seed(filled, before = seed.slots)
        }
    }

    private fun showLaunchError(label: String) {
        launchError.value = LaunchError(label)
        errorJob?.cancel()
        errorJob = viewModelScope.launch {
            delay(LAUNCH_ERROR_MILLIS)
            launchError.value = null
        }
    }

    private companion object {
        const val LAUNCH_ERROR_MILLIS = 2_500L
    }
}
