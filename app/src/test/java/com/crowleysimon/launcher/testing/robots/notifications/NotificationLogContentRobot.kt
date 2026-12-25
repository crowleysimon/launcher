package com.crowleysimon.launcher.testing.robots.notifications

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.screens.log.LogItem
import com.crowleysimon.launcher.ui.screens.log.NotificationLogContent
import com.crowleysimon.launcher.ui.screens.log.NotificationLogUiState
import org.junit.Assert.assertTrue

/** Hosts stateless log content and measures the original text-inset contracts. */
class NotificationLogContentRobot(
    harness: ScreenTestHarness,
) : NotificationRobot<ScreenTestHarness>(harness) {

    fun show(
        state: NotificationLogUiState,
        onOpen: (LogItem) -> Unit = {},
        onClear: () -> Unit = {},
        onGrant: () -> Unit = {},
    ) {
        driver.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    NotificationLogContent(
                        state = state,
                        timestamp = { "14:32" },
                        iconLoader = { null },
                        onOpen = onOpen,
                        onClear = onClear,
                        onGrant = onGrant,
                        onClose = {},
                    )
                }
            }
        }
    }

    fun assertCopyInset(text: String, copyName: String, substring: Boolean = false) {
        val left = withCompose {
            onNodeWithText(text, substring = substring).getUnclippedBoundsInRoot().left
        }
        assertTrue("the $copyName started at $left", left >= 12.dp)
    }
}
