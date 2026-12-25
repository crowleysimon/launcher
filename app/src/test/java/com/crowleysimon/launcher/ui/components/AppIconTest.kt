package com.crowleysimon.launcher.ui.components

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.components.AppIconRobot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppIconTest {
    @get:Rule
    val harness = ScreenTestHarness()

    private val appIcon = AppIconRobot(harness)

    @Test
    fun `a missing icon shows the monogram`() {
        appIcon.render(icon = null, label = "Phone", size = 48.dp)

        appIcon.assertMonogramExists("P")
    }

    @Test
    fun `an icon renders without the monogram`() {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).asImageBitmap()
        appIcon.render(icon = bitmap, label = "Phone", size = 48.dp)

        appIcon.assertMonogramDoesNotExist("P")
    }
}
