package com.crowleysimon.launcher.ui.screens.log

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.apps.IconLoader
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.notifications.NotificationLog
import com.crowleysimon.launcher.notifications.NotificationOpenTargets
import com.crowleysimon.launcher.ui.NotificationAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LogItem(
    val notification: FilteredNotification,
    val appLabel: String,
    val entry: AppEntry?,
)

data class NotificationLogUiState(
    val accessGranted: Boolean = false,
    val items: List<LogItem> = emptyList(),
    val launchError: String? = null,
)

@HiltViewModel
class NotificationLogViewModel @Inject constructor(
    private val log: NotificationLog,
    repository: InstalledAppsRepository,
    private val openTargets: NotificationOpenTargets,
    private val access: NotificationAccess,
    private val launcher: AppLauncher,
    private val iconLoader: IconLoader,
    private val clock: Clock,
) : ViewModel() {
    private val launchError = MutableStateFlow<String?>(null)
    private var errorJob: Job? = null

    val state: StateFlow<NotificationLogUiState> =
        combine(log.entries, repository.entries, access.granted, launchError) { entries, apps, granted, error ->
            val byPackage = apps.associateBy { it.packageName }
            NotificationLogUiState(
                accessGranted = granted,
                items = entries.map { notification ->
                    val app = byPackage[notification.packageName]
                    LogItem(
                        notification = notification,
                        appLabel = app?.label ?: notification.packageName,
                        entry = app,
                    )
                },
                launchError = error,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, NotificationLogUiState())

    suspend fun icon(entry: AppEntry): ImageBitmap? =
        iconLoader.icon(entry.packageName, entry.versionCode)

    fun timestamp(item: LogItem): String =
        NotificationLogFormat.timestamp(item.notification.postedAt, clock, Locale.getDefault())

    fun open(item: LogItem) {
        val sent = openTargets.get(item.notification.key)?.let { pending ->
            runCatching { pending.send() }.isSuccess
        } == true
        if (sent) openTargets.remove(item.notification.key)

        if (sent || item.entry?.let(launcher::launch) == true) {
            viewModelScope.launch { runCatching { log.remove(item.notification.key) } }
        } else {
            showLaunchError(item.appLabel)
        }
    }

    fun clear() {
        val keys = state.value.items.map { it.notification.key }
        viewModelScope.launch {
            runCatching { log.clear() }.onSuccess {
                keys.forEach(openTargets::remove)
            }
        }
    }

    fun grant() {
        viewModelScope.launch {
            access.settingsIntent()?.let(launcher::launchIntent)
        }
    }

    private fun showLaunchError(label: String) {
        launchError.value = label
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
