package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.ScrimDimFlowRobot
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
    val scrimRobot = ScrimDimFlowRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = scrimRobot.pump

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app("com.example.camera", "Camera"))
        TestDoubles.packageSource.notifyChange()
        scrimRobot.awaitTile()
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

    private fun scrimPixel() = scrimRobot.scrimPixel()

    private fun clockAreaPixel() = scrimRobot.clockAreaPixel()

    private fun statusBarUsesDarkIcons(): Boolean = scrimRobot.statusBarUsesDarkIcons()

    private fun dispatch(keyCode: Int) = scrimRobot.dispatch(keyCode)

    @Test
    fun `the stored wallpaper dim reaches the scrim alpha`() {
        onStore(pump) { settings.setWallpaperDim(0f) }
        scrimRobot.idle()
        val clear = scrimPixel()

        onStore(pump) { settings.setWallpaperDim(0.85f) }
        scrimRobot.idle()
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
            scrimRobot.idle()

            assertFalse(
                "a Home background at $dim dim must use light status-bar icons",
                statusBarUsesDarkIcons(),
            )
        }

        onStore(pump) { settings.setWallpaperDim(0.85f) }
        scrimRobot.idle()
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
        scrimRobot.awaitText("Default home", substring = true)
        scrimRobot.awaitDarkStatusBarIcons()
        assertTrue(
            "Settings keeps the light theme's dark status-bar icons",
            statusBarUsesDarkIcons(),
        )
    }
}
