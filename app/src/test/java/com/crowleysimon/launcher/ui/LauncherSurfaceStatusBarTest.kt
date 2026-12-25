package com.crowleysimon.launcher.ui

import com.crowleysimon.launcher.testing.robots.LauncherSurfaceStatusBarRobot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Home keeps light status-bar icons in the light theme, but the wallpaper can
 * be bright even when its dim is off. The status-bar strip therefore has its
 * own minimum scrim: at dim 0 a light wallpaper must still be darkened under
 * the clock and battery, while the rest of Home stays undimmed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w270dp-h360dp-notnight")
class LauncherSurfaceStatusBarTest {
    @get:Rule val surface = LauncherSurfaceStatusBarRobot()

    @Test
    fun `home paints a dark status-bar scrim over a light wallpaper at zero dim`() {
        surface.assertHomePaintsDarkStatusBarScrimOverLightWallpaperAtZeroDim()
    }
}
