package com.crowleysimon.launcher.testing.robots.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import com.crowleysimon.launcher.ui.screens.settings.SettingsScreen
import com.crowleysimon.launcher.ui.screens.settings.SettingsUiState
import com.crowleysimon.launcher.ui.screens.settings.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Store-backed SettingsScreen values, navigation actions, and native D-pad behavior. */
class SettingsScreenRobot : ScreenTestHarness() {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    fun render(navigator: Navigator, viewModel: SettingsViewModel) {
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    SettingsScreen(navigator = navigator, viewModel = viewModel)
                }
            }
        }
    }

    /** Four stores feed the state; retain the original state wait followed by Compose idle. */
    fun awaitInitialState(viewModel: SettingsViewModel, expected: SettingsUiState) {
        waitUntil(TIMEOUT) { viewModel.state.value == expected }
        waitForIdle()
    }

    fun awaitRoleHeld(viewModel: SettingsViewModel) {
        waitUntil(TIMEOUT) { viewModel.state.value.roleHeld }
        waitForIdle()
    }

    fun awaitHiddenCount(viewModel: SettingsViewModel, expected: Int) {
        waitUntil(TIMEOUT) { viewModel.state.value.hiddenCount == expected }
        waitForIdle()
    }

    fun awaitNotificationAccessGranted(viewModel: SettingsViewModel) {
        waitUntil(TIMEOUT) { viewModel.state.value.notificationAccessGranted }
        waitForIdle()
    }

    fun awaitCurrentScreen(navigator: Navigator, expected: Screen) {
        waitUntil(TIMEOUT) { navigator.current == expected }
        waitForIdle()
    }

    fun awaitDefaultHomeRoleRequest(launcher: FakeAppLauncher) {
        waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }
    }

    fun awaitStoredHintBarStyle(settings: SettingsStore, expected: HintBarStyle) {
        waitUntil(TIMEOUT) {
            runBlocking { settings.hintBarStyle.first() } == expected
        }
        waitForIdle()
    }

    fun awaitWallpaperDimChanged(settings: SettingsStore, before: Float) {
        waitUntil(TIMEOUT) { runBlocking { settings.wallpaperDim.first() } != before }
        waitForIdle()
    }

    fun assertSixRowsAreNumberedAndTitled() {
        assertTextExists(str(R.string.title_settings))
        assertTextExists("1 ${str(R.string.settings_default_home)}")
        assertTextExists("2 ${str(R.string.settings_hidden_apps)}")
        assertTextExists("3 ${str(R.string.settings_notification_filter)}")
        assertTextExists("4 Notification log")
        assertTextExists("5 ${str(R.string.settings_hint_bar)}")
        assertTextExists("6 ${str(R.string.settings_wallpaper_dim)}")
    }

    fun assertUnheldHomeRoleIsOffered() {
        assertTextExists(str(R.string.settings_default_home_no))
        assertTextAbsent(str(R.string.settings_default_home_yes))
    }

    fun assertHeldHomeRoleIsNotOffered() {
        assertTextExists(str(R.string.settings_default_home_yes))
        assertTextAbsent(str(R.string.settings_default_home_no))
    }

    fun assertHiddenCount(value: Int) = assertTextExists(hiddenCount(value))

    fun assertHiddenCountAbsent(value: Int) = assertTextAbsent(hiddenCount(value))

    fun assertFilterAccessNeeded() {
        assertTextExists(str(R.string.filter_access_needed_settings))
        assertTextAbsent(str(R.string.filter_off))
    }

    fun assertFilterOffAfterGrant() {
        assertTextExists(str(R.string.filter_off))
        assertTextAbsent(str(R.string.filter_access_needed_settings))
    }

    fun assertFilteredAppCount(value: Int) {
        assertTextExists(context.resources.getQuantityString(R.plurals.filtered_apps_count, value, value))
    }

    fun assertHintBarStyle(style: HintBarStyle) {
        val label = when (style) {
            HintBarStyle.DEFAULT -> R.string.hint_style_default
            HintBarStyle.COMPACT -> R.string.hint_style_compact
            HintBarStyle.OFF -> R.string.hint_style_off
        }
        assertTextExists(str(label))
    }

    fun assertWallpaperDimPercent(percent: Int) = assertTextExists(str(R.string.dim_percent, percent))

    fun assertWallpaperDimOffAbsent() = assertTextAbsent(str(R.string.dim_off))

    fun openHiddenApps() = clickRow("2 ${str(R.string.settings_hidden_apps)}")

    fun openNotificationFilter() = clickRow("3 ${str(R.string.settings_notification_filter)}")

    fun openNotificationLog() = clickRow("4 Notification log")

    fun requestDefaultHomeRole() = clickRow("1 ${str(R.string.settings_default_home)}")

    /** The list owns the D-pad, so each key goes to the focusable root exactly as before. */
    fun focusRows(times: Int) {
        repeat(times) { press(Key.DirectionDown) }
    }

    fun cycleFocusedRowRight() = press(Key.DirectionRight)

    fun assertChangeHintAbsent() = assertTextAbsent(str(R.string.hint_change))

    fun assertChangeHintShown() = assertTextExists(str(R.string.hint_change))

    private fun press(direction: Key) = withCompose {
        onRoot().performKeyInput { pressKey(direction) }
    }

    private fun clickRow(text: String) = withCompose {
        onNodeWithText(text).performClick()
    }

    private fun assertTextExists(text: String) = withCompose {
        onNodeWithText(text).assertExists()
    }

    private fun assertTextAbsent(text: String) = withCompose {
        onNodeWithText(text).assertDoesNotExist()
    }

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun hiddenCount(value: Int) =
        context.resources.getQuantityString(R.plurals.hidden_apps_count, value, value)

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
