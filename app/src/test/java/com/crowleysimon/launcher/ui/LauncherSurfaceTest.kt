package com.crowleysimon.launcher.ui

import com.crowleysimon.launcher.testing.robots.LauncherSurfaceRobot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LauncherSurfaceTest {
    @get:Rule val surface = LauncherSurfaceRobot()

    @Test
    fun `home uses the on-wallpaper content colour in either theme`() {
        surface.assertHomeUsesOnWallpaperContentColourInEitherTheme()
    }

    @Test
    fun `other screens keep the theme content colour`() {
        surface.assertOtherScreensKeepThemeContentColour()
    }

    @Test
    fun `the dim scrim only covers home`() {
        surface.assertDimScrimOnlyCoversHome()
    }
}
