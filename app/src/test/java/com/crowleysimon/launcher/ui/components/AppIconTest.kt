package com.crowleysimon.launcher.ui.components

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.robolectric.RobolectricTestRunner
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(RobolectricTestRunner::class)
class AppIconTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `a missing icon shows the monogram`() {
        compose.setContent {
            MaterialTheme { AppIcon(icon = null, label = "Phone", size = 48.dp) }
        }

        compose.onNodeWithText("P").assertExists()
    }

    @Test
    fun `an icon renders without the monogram`() {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).asImageBitmap()
        compose.setContent {
            MaterialTheme {
                AppIcon(icon = bitmap, label = "Phone", size = 48.dp)
            }
        }

        compose.onNodeWithText("P").assertDoesNotExist()
    }
}
