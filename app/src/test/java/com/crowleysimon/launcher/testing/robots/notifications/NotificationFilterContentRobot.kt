package com.crowleysimon.launcher.testing.robots.notifications

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.screens.filter.NotificationFilterContent
import com.crowleysimon.launcher.ui.screens.filter.NotificationFilterUiState

/** Hosts the stateless filter content; callbacks and fixtures remain explicit in its tests. */
class NotificationFilterContentRobot(
    harness: ScreenTestHarness,
) : NotificationRobot<ScreenTestHarness>(harness) {

    fun show(
        state: NotificationFilterUiState,
        onToggle: (String) -> Unit = {},
        onGrant: () -> Unit = {},
    ) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    NotificationFilterContent(
                        state = state,
                        iconLoader = { null },
                        onToggle = onToggle,
                        onGrant = onGrant,
                        onClose = {},
                    )
                }
            }
        }
    }
}
