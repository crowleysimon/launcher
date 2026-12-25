package com.crowleysimon.launcher.testing.robots.notifications

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.screens.filter.NotificationFilterScreen
import com.crowleysimon.launcher.ui.screens.filter.NotificationFilterViewModel

/** Owns the isolated real filter screen and its native Compose key input. */
class NotificationFilterScreenRobot(
    harness: ScreenTestHarness,
) : NotificationRobot<ScreenTestHarness>(harness) {

    fun show(
        navigator: Navigator,
        viewModel: NotificationFilterViewModel,
        expectedApps: Int,
    ) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    NotificationFilterScreen(
                        navigator = navigator,
                        viewModel = viewModel,
                    )
                }
            }
        }
        waitUntil(NOTIFICATION_TIMEOUT) { viewModel.state.value.apps.size == expectedApps }
        waitForIdle()
    }

    fun clickApp(label: String) = clickText(label)

    fun clickAccessRow(title: String) = clickText(title)

    fun pressDown() = pressComposeKey(Key.DirectionDown)

    fun pressCenter() = pressComposeKey(Key.DirectionCenter)

    private fun pressComposeKey(key: Key) = withCompose {
        onRoot().performKeyInput { pressKey(key) }
    }
}
