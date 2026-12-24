package com.crowleysimon.launcher.ui.screens.home

import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.apps.CatalogueStatus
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Nine identity-preserving pins joined to immutable catalogue states. */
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
            repository.snapshot,
            combine(launchError, dialerFailed, log.entries, glanceStatus.status) { error, dialer, entries, status ->
                Transient(error, dialer, entries.size, status)
            },
        ) { entries, seed, snapshot, transient ->
            HomeUiState(
                slots = seed.slots.mapIndexed { index, reference ->
                    val entry = reference?.let { InstalledAppsRepository.resolve(entries, it) }
                    HomeSlot(
                        index = index,
                        assignedPackage = entry?.packageName ?: reference,
                        entry = entry,
                    )
                },
                launchError = transient.launchError,
                dialerFailed = transient.dialerFailed,
                filteredCount = transient.filteredCount,
                // Empty assignments become actionable only after successful, settled results.
                seedingComplete = seed.seeded || snapshot.status == CatalogueStatus.SuccessEmpty,
                glanceStatus = transient.glanceStatus,
                catalogueStatus = snapshot.status,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState(seedingComplete = false))

    init {
        seedAndMigrateIfNeeded()
    }

    suspend fun icon(entry: AppEntry): ImageBitmap? = iconLoader.icon(entry)

    fun launchSlot(index: Int) {
        val entry = state.value.slots.getOrNull(index)?.entry ?: return
        if (!launcher.launch(entry)) showLaunchError(entry.label)
    }

    /** Also accessible when the initial empty/error grid has no active app. */
    fun retryCatalogue() {
        viewModelScope.launch { repository.refresh() }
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

    private fun seedAndMigrateIfNeeded() {
        viewModelScope.launch {
            val initial = settings.seedState.first()
            // An initially empty catalogue may later discover its first apps. Do not finalize
            // first-run defaults on that early empty snapshot; manual assignment remains available
            // through HomeUiState and does not depend on this seeding coroutine.
            val snapshot = repository.snapshot.first { it.status == CatalogueStatus.SuccessNonEmpty }
            val entries = snapshot.entries
            if (!initial.seeded) {
                val filled = DefaultSeeds.fill(
                    current = initial.slots,
                    installed = entries.filter {
                        !it.isShortcut && it.key.user == android.os.Process.myUserHandle()
                    }.map { it.packageName }.toSet(),
                ).map { reference ->
                    reference?.let { InstalledAppsRepository.resolve(entries, it)?.stableId ?: reference }
                }
                settings.seed(filled, before = initial.slots)
            }
            // Keep missing apps as unresolved placeholders; migrate only currently known entries.
            settings.migrateSlots { reference ->
                InstalledAppsRepository.resolve(entries, reference)?.stableId ?: reference
            }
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
