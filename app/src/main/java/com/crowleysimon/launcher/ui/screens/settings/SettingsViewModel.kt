package com.crowleysimon.launcher.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.notifications.NotificationLog
import com.crowleysimon.launcher.settings.EmptyFamilyPreferencesSource
import com.crowleysimon.launcher.settings.FamilyPreferencesSource
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.IconShape
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.settings.WallpaperDims
import com.crowleysimon.launcher.settings.resolveHintBarStyle
import com.crowleysimon.launcher.ui.HomeRole
import com.crowleysimon.launcher.ui.NotificationAccess
import com.crowleysimon.launcher.ui.openHomeSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SettingsUiState(
    val roleHeld: Boolean = false,
    val hiddenCount: Int = 0,
    val filteredCount: Int = 0,
    val logCount: Int = 0,
    val notificationAccessGranted: Boolean = false,
    val hintBarStyle: HintBarStyle = HintBarStyle.DEFAULT,
    val hintBarFollowsFamily: Boolean = false,
    val canResetHintBarToFamily: Boolean = false,
    val wallpaperDim: Float = WallpaperDims.DEFAULT,
    val iconShape: IconShape = IconShape.DEFAULT,
)

sealed interface SettingsEvent {
    data object OpenHiddenApps : SettingsEvent
    data object OpenNotificationFilter : SettingsEvent
    data object OpenNotificationLog : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val role: HomeRole,
    private val settings: SettingsStore,
    private val access: NotificationAccess,
    private val launcher: AppLauncher,
    private val log: NotificationLog? = null,
    private val familyPreferences: FamilyPreferencesSource = EmptyFamilyPreferencesSource,
) : ViewModel() {
    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events: Flow<SettingsEvent> = _events.receiveAsFlow()

    private val settingLock = Mutex()

    private data class AppearanceSlice(
        val hintBarStyle: HintBarStyle,
        val hintBarFollowsFamily: Boolean,
        val canResetHintBarToFamily: Boolean,
        val wallpaperDim: Float,
        val iconShape: IconShape,
        val logCount: Int,
    )

    val state: StateFlow<SettingsUiState> =
        combine(
            role.held,
            settings.hidden,
            settings.filtered,
            access.granted,
            combine(
                settings.hintBarStyleOverride,
                familyPreferences.preferences,
                settings.wallpaperDim,
                settings.iconShape,
                log?.entries ?: flowOf(emptyList()),
            ) { localOverride, family, dim, iconShape, entries ->
                AppearanceSlice(
                    hintBarStyle = resolveHintBarStyle(localOverride, family),
                    hintBarFollowsFamily = localOverride == null && family != null,
                    canResetHintBarToFamily = localOverride != null && family != null,
                    wallpaperDim = dim,
                    iconShape = iconShape,
                    logCount = entries.size,
                )
            },
        ) { held, hidden, filtered, granted, appearance ->
            SettingsUiState(
                roleHeld = held,
                hiddenCount = hidden.size,
                filteredCount = filtered.size,
                logCount = appearance.logCount,
                notificationAccessGranted = granted,
                hintBarStyle = appearance.hintBarStyle,
                hintBarFollowsFamily = appearance.hintBarFollowsFamily,
                canResetHintBarToFamily = appearance.canResetHintBarToFamily,
                wallpaperDim = appearance.wallpaperDim,
                iconShape = appearance.iconShape,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState())

    fun activate(row: Int) {
        viewModelScope.launch {
            when (row) {
                0 -> if (role.isHeld()) {
                    launcher.openHomeSettings()
                } else {
                    val launched = role.canRequest() &&
                        role.requestIntent()?.let(launcher::launchRoleRequest) == true
                    if (!launched) launcher.openHomeSettings()
                }

                1 -> _events.send(SettingsEvent.OpenHiddenApps)

                2 -> _events.send(SettingsEvent.OpenNotificationFilter)

                3 -> _events.send(SettingsEvent.OpenNotificationLog)

                4 -> cycleHintBarStyle(1)

                5 -> cycleWallpaperDim(1)

                6 -> cycleIconShape(1)
            }
        }
    }

    fun cycleHintBarStyle(direction: Int) {
        viewModelScope.launch {
            // Serialise read-modify-write: rapid Left/Right presses otherwise
            // both read the old value and the setting only moves one step.
            settingLock.withLock {
                val styles = HintBarStyle.entries
                val current = resolveHintBarStyle(
                    localOverride = settings.hintBarStyleOverride.first(),
                    family = familyPreferences.preferences.first(),
                )
                val next = styles[(current.ordinal + direction).mod(styles.size)]
                settings.setHintBarStyle(next)
            }
        }
    }

    fun resetHintBarStyle() {
        viewModelScope.launch {
            settingLock.withLock {
                settings.clearHintBarStyle()
            }
        }
    }

    fun cycleWallpaperDim(direction: Int) {
        viewModelScope.launch {
            settingLock.withLock {
                settings.setWallpaperDim(
                    WallpaperDims.step(settings.wallpaperDim.first(), direction),
                )
            }
        }
    }

    fun cycleIconShape(direction: Int) {
        viewModelScope.launch {
            settingLock.withLock {
                settings.setIconShape(settings.iconShape.first().step(direction))
            }
        }
    }
}
