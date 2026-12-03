package com.crowleysimon.launcher.ui

import android.content.res.Configuration
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.crowleysimon.launcher.ui.theme.HomePalette
import com.crowleysimon.launcher.ui.theme.LauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LauncherSurfaceTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `home uses the on-wallpaper content colour in either theme`() {
        var darkTheme by mutableStateOf(false)
        var actual: Color? = null
        compose.setContent {
            val configuration = LocalConfiguration.current
            val uiMode = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()
            val themed = Configuration(configuration).apply {
                this.uiMode = uiMode or if (darkTheme) {
                    Configuration.UI_MODE_NIGHT_YES
                } else {
                    Configuration.UI_MODE_NIGHT_NO
                }
            }
            CompositionLocalProvider(LocalConfiguration provides themed) {
                LauncherTheme {
                    LauncherSurface(onHome = true, wallpaperDim = 0.55f) {
                        actual = LocalContentColor.current
                    }
                }
            }
        }

        for (dark in listOf(false, true)) {
            darkTheme = dark
            compose.waitForIdle()
            compose.runOnIdle {
                // Home's tile labels live on the wallpaper, not on the light
                // theme's surface, so the content colour never goes dark.
                assertEquals(HomePalette.OnWallpaper, actual)
            }
        }
    }

    @Test
    fun `other screens keep the theme content colour`() {
        var expected: Color? = null
        var actual: Color? = null
        compose.setContent {
            LauncherTheme {
                expected = MaterialTheme.colorScheme.onBackground
                LauncherSurface(onHome = false, wallpaperDim = 0.55f) {
                    actual = LocalContentColor.current
                }
            }
        }

        compose.runOnIdle { assertEquals(expected, actual) }
    }

    @Test
    fun `the dim scrim only covers home`() {
        var onHome by mutableStateOf(true)
        compose.setContent {
            LauncherTheme {
                LauncherSurface(onHome = onHome, wallpaperDim = 0.55f) {}
            }
        }

        compose.onNodeWithTag("home-scrim").assertExists()

        compose.runOnIdle { onHome = false }
        compose.onNodeWithTag("home-scrim").assertDoesNotExist()
    }
}
