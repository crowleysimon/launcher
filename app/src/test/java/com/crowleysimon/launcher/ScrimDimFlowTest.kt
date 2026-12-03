package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.view.WindowCompat
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.onStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * CHR-02: the stored wallpaper dim reaches the scrim's alpha.
 *
 * The scrim is a colour no semantics property exposes, so the observable is a
 * real pixel capture with Robolectric's NATIVE graphics (legacy graphics
 * returns transparent images and would prove nothing). The stored value is
 * changed through the real `SettingsStore` while the activity is up; only the
 * production `Color.Black.copy(alpha = wallpaperDim)` can explain the pixel
 * moving.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class ScrimDimFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { composeRule.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app("com.example.camera", "Camera"))
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    /**
     * A pixel in Home's empty side margin, below the status-bar scrim, as
     * rendered by the real activity. The status-bar strip has its own minimum
     * scrim, and the centre is covered by the middle tile's label plate, so
     * neither can measure the wallpaper dim.
     */
    private fun scrimPixel() = composeRule
        .onNodeWithTag("home-scrim")
        .captureToImage()
        .toPixelMap()
        .let { map -> map[2, map.height / 2] }

    /**
     * Where the system clock sits, as rendered by the Home window. Robolectric
     * does not draw the system bars themselves, so this proves the scrim the
     * icons sit on rather than the icons' glyphs.
     */
    private fun clockAreaPixel() = composeRule
        .onNodeWithTag("home-scrim")
        .captureToImage()
        .toPixelMap()
        .let { map -> map[8, 8] }

    private fun statusBarUsesDarkIcons(): Boolean =
        WindowCompat.getInsetsController(
            composeRule.activity.window,
            composeRule.activity.window.decorView,
        ).isAppearanceLightStatusBars

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    @Test
    fun `the stored wallpaper dim reaches the scrim alpha`() {
        onStore(pump) { settings.setWallpaperDim(0f) }
        composeRule.waitForIdle()
        val clear = scrimPixel()

        onStore(pump) { settings.setWallpaperDim(0.85f) }
        composeRule.waitForIdle()
        val dimmed = scrimPixel()

        // The captured scrim is black; its alpha is the stored dim, on the nose.
        assertEquals("a 0 dim must draw no scrim", 0f, clear.alpha, 0.01f)
        assertEquals("an 0.85 dim must draw a 0.85 scrim", 0.85f, dimmed.alpha, 0.01f)
    }

    @Test
    fun homeAlwaysUsesLightStatusBarIconsButSettingsKeepsThemeIcons() {
        // Home sits on the wallpaper in every theme. Its status-bar strip has
        // its own minimum scrim, so the icons stay light at every preset even
        // when the rest of the wallpaper is barely dimmed.
        for (dim in listOf(0f, 0.55f, 0.85f)) {
            onStore(pump) { settings.setWallpaperDim(dim) }
            composeRule.waitForIdle()

            assertFalse(
                "a Home background at $dim dim must use light status-bar icons",
                statusBarUsesDarkIcons(),
            )
        }

        onStore(pump) { settings.setWallpaperDim(0.85f) }
        composeRule.waitForIdle()
        val scrim = scrimPixel()
        val clockArea = clockAreaPixel()
        assertEquals(
            "the clock area must sit on the same dark scrim as the rest of Home",
            scrim,
            clockArea,
        )
        assertEquals("the clock area's scrim is 85% black", 0.85f, clockArea.alpha, 0.01f)

        // An empty Home grid makes * go straight to Settings; the opaque light
        // surface there must restore the theme's dark status-bar icons.
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)
        composeRule.waitUntil(5_000) { statusBarUsesDarkIcons() }
        assertTrue(
            "Settings keeps the light theme's dark status-bar icons",
            statusBarUsesDarkIcons(),
        )
    }
}
