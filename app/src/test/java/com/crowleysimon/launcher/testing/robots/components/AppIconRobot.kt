package com.crowleysimon.launcher.testing.robots.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.components.AppIcon

/** Owns icon/monogram composition and its text semantics. */
class AppIconRobot(
    driver: ScreenTestHarness,
) : ScreenRobot<ScreenTestHarness>(driver) {
    fun render(icon: ImageBitmap?, label: String, size: Dp) {
        driver.setContent {
            MaterialTheme { AppIcon(icon = icon, label = label, size = size) }
        }
    }

    fun assertMonogramExists(monogram: String) {
        driver.withCompose { onNodeWithText(monogram).assertExists() }
    }

    fun assertMonogramDoesNotExist(monogram: String) {
        driver.withCompose { onNodeWithText(monogram).assertDoesNotExist() }
    }
}
