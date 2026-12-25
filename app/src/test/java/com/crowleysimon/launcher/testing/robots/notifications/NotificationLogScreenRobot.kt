package com.crowleysimon.launcher.testing.robots.notifications

import android.view.KeyEvent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.HardwareKey
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import com.crowleysimon.launcher.ui.screens.log.NotificationLogScreen
import com.crowleysimon.launcher.ui.screens.log.NotificationLogViewModel

/** Owns the isolated log screen, controller key delivery, and clear-dialog gestures. */
class NotificationLogScreenRobot(
    harness: ScreenTestHarness,
) : NotificationRobot<ScreenTestHarness>(harness) {

    private lateinit var navigator: Navigator
    private lateinit var controller: AppController

    fun show(viewModel: NotificationLogViewModel, accessGranted: Boolean) {
        navigator = Navigator().apply { push(Screen.NotificationLog) }
        controller = AppController(navigator)
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    NotificationLogScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        // The access state arrives from the fake; the log is seeded by the test.
        waitUntil(NOTIFICATION_TIMEOUT) { viewModel.state.value.accessGranted == accessGranted }
        waitForIdle()
    }

    fun pressCenter(): Boolean = controller.handleDpad(KeyEvent.KEYCODE_DPAD_CENTER, true)

    fun pressStar(): Boolean = controller.handleKey(HardwareKey.Star)

    fun clickLastText(text: String) = withCompose {
        onAllNodesWithText(text).onLast().performClick()
    }
}
