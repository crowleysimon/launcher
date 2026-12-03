package com.crowleysimon.launcher.apps

import com.crowleysimon.launcher.di.ApplicationScope
import com.crowleysimon.launcher.di.IoDispatcher
import com.crowleysimon.launcher.settings.SettingsStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The catalogue as the UI sees it: installed apps with custom labels applied
 * and sorted by the displayed name, refreshed on process start and on every
 * package change signal. Keeps the last good list across a failed query.
 */
@Singleton
class InstalledAppsRepository @Inject constructor(
    private val source: PackageSource,
    private val settings: SettingsStore,
    @IoDispatcher private val io: CoroutineDispatcher,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val installed = MutableStateFlow<List<AppEntry>>(emptyList())

    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    /** True when the latest query settled without any installed apps to show. */
    private val _emptyCatalogue = MutableStateFlow(false)
    val emptyCatalogue: StateFlow<Boolean> = _emptyCatalogue.asStateFlow()

    val entries: StateFlow<List<AppEntry>> =
        combine(installed, settings.labels) { apps, labels ->
            apps
                .map { entry -> labels[entry.packageName]?.let { entry.copy(label = it) } ?: entry }
                .let { AppSorter.sortedByLabel(it) }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch { refresh() }
        scope.launch { source.changes.collect { refresh() } }
    }

    suspend fun refresh() {
        withContext(io) {
            runCatching { source.query() }
                .onSuccess { loaded ->
                    installed.value = loaded
                    _failed.value = false
                    _emptyCatalogue.value = loaded.isEmpty()
                }
                .onFailure {
                    _failed.value = true
                    _emptyCatalogue.value = installed.value.isEmpty()
                }
        }
    }

    fun entry(packageName: String): AppEntry? =
        entries.value.firstOrNull { it.packageName == packageName }
}
