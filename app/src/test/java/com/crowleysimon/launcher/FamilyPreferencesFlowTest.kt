package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.family.ui.components.FamilyHintBarStyle
import com.crowleysimon.family.ui.prefs.FamilyPreferences
import com.crowleysimon.family.ui.prefs.FamilyThemeMode
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end integration of shared family preferences through [MainActivity],
 * [SettingsStore], and `SettingsScreen`: family defaults drive the live HintBar
 * across screens, local overrides supersede them, and pressing `*` ("Follow
 * family") on the Hint bar row clears the local override cleanly.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class FamilyPreferencesFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { launcher.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp("com.example.camera", "Camera"),
        )
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `family hint bar Off hides Home hints and Settings shows family suffix without reset hint`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.OFF,
        )

        // With family preference OFF and no local override, Home hides its HintBar.
        launcher.home.awaitAllAppsHintHidden()
        launcher.home.assertMoreHintAbsent()
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })

        launcher.settings.openToDefaultHome()
        launcher.settings.focusRow(5)

        launcher.settings.awaitHintBarStyle("Off (Family)", substring = false)
        launcher.settings.assertFollowFamilyHintAbsent()
    }

    @Test
    fun `local hint bar override supersedes family preference and star key resets back to family`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.OFF,
        )
        launcher.home.awaitAllAppsHintHidden()

        // Open Settings and override Hint bar locally from OFF -> DEFAULT.
        launcher.settings.openToDefaultHome()
        launcher.settings.focusRow(5)
        launcher.settings.awaitHintBarStyle("Off (Family)", substring = false)

        launcher.press(KeyEvent.KEYCODE_DPAD_RIGHT)

        launcher.settings.awaitFollowFamilyHint()
        assertEquals(
            HintBarStyle.DEFAULT,
            onStore(pump) { settings.hintBarStyleOverride.first() },
        )

        // Returning to Home shows the HintBar again because the local override wins.
        launcher.pressBack()
        launcher.home.awaitTile()
        launcher.home.awaitAllAppsHint()

        // Back in Settings row 5, hardware Star resets to following family preferences.
        launcher.settings.openToDefaultHome()
        launcher.settings.focusRow(5)
        launcher.settings.awaitFollowFamilyHint()

        launcher.press(KeyEvent.KEYCODE_STAR)

        launcher.settings.awaitHintBarStyle("Off (Family)", substring = false)
        launcher.settings.awaitFollowFamilyHintGone()
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })

        // Returning to Home hides the HintBar again now that family preference is restored.
        launcher.pressBack()
        launcher.home.awaitTile()
        launcher.home.awaitAllAppsHintHidden()
    }

    @Test
    fun `held star on Hint bar row resets once cleanly and star on other Settings rows does not reset`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.COMPACT,
        )

        launcher.settings.openToDefaultHome()
        launcher.settings.focusRow(5)
        launcher.settings.awaitHintBarStyle("Compact (Family)", substring = false)

        // Override locally: COMPACT -> OFF.
        launcher.press(KeyEvent.KEYCODE_DPAD_RIGHT)
        launcher.waitUntil(5_000) {
            onStore(pump) { settings.hintBarStyleOverride.first() } == HintBarStyle.OFF
        }

        // Moving to row 6 (Wallpaper dim) and pressing Star must NOT reset the Hint bar override.
        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.press(KeyEvent.KEYCODE_STAR)
        assertEquals(
            HintBarStyle.OFF,
            onStore(pump) { settings.hintBarStyleOverride.first() },
        )

        // Moving back to row 5 and holding Star resets cleanly on the initial press.
        launcher.press(KeyEvent.KEYCODE_DPAD_UP)
        launcher.hold(KeyEvent.KEYCODE_STAR, repeats = 3)

        launcher.settings.awaitHintBarStyle("Compact (Family)", substring = false)
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })
    }

    @Test
    fun `live family preference change updates Settings while following family`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.COMPACT,
        )

        launcher.settings.openToDefaultHome()
        launcher.settings.focusRow(5)
        launcher.settings.awaitHintBarStyle("Compact (Family)", substring = false)

        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.DARK,
            hintBarStyle = FamilyHintBarStyle.DEFAULT,
        )

        launcher.settings.awaitHintBarStyle("Default (Family)", substring = false)
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })
    }
}
