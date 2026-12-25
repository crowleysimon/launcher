package com.crowleysimon.launcher

import android.content.Intent
import com.crowleysimon.family.ui.components.FamilyHintBarStyle
import com.crowleysimon.family.ui.prefs.FamilyPreferences
import com.crowleysimon.family.ui.prefs.FamilyThemeMode
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.settings.FamilyPreferencesFlowRobot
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
    val app = FamilyPreferencesFlowRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { app.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.example.camera", "Camera"),
        )
        TestDoubles.packageSource.notifyChange()
        app.awaitHomeTile()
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

    private fun openSettings() = app.openSettings()

    private fun selectRow(screenRow: Int) = app.focusSettingsRow(screenRow)

    @Test
    fun `family hint bar Off hides Home hints and Settings shows family suffix without reset hint`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.OFF,
        )

        // With family preference OFF and no local override, Home hides its HintBar.
        app.awaitAllAppsHintHidden()
        app.assertMoreHintAbsent()
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })

        openSettings()
        selectRow(5)

        app.awaitFamilyHintBarStyle("Off (Family)")
        app.assertFollowFamilyHintAbsent()
    }

    @Test
    fun `local hint bar override supersedes family preference and star key resets back to family`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.OFF,
        )
        app.awaitAllAppsHintHidden()

        // Open Settings and override Hint bar locally from OFF -> DEFAULT.
        openSettings()
        selectRow(5)
        app.awaitFamilyHintBarStyle("Off (Family)")

        app.cycleFocusedRowRight()

        app.awaitFollowFamilyHint()
        assertEquals(
            HintBarStyle.DEFAULT,
            onStore(pump) { settings.hintBarStyleOverride.first() },
        )

        // Returning to Home shows the HintBar again because the local override wins.
        app.pressBack()
        app.awaitHomeWithAllApps()

        // Back in Settings row 5, hardware Star resets to following family preferences.
        openSettings()
        selectRow(5)
        app.awaitFollowFamilyHint()

        app.pressStar()

        app.awaitFamilyHintBarStyle("Off (Family)")
        app.awaitFollowFamilyHintGone()
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })

        // Returning to Home hides the HintBar again now that family preference is restored.
        app.pressBack()
        app.awaitHomeTile()
        app.awaitAllAppsHintHidden()
    }

    @Test
    fun `held star on Hint bar row resets once cleanly and star on other Settings rows does not reset`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.COMPACT,
        )

        openSettings()
        selectRow(5)
        app.awaitFamilyHintBarStyle("Compact (Family)")

        // Override locally: COMPACT -> OFF.
        app.cycleFocusedRowRight()
        app.waitUntil(5_000) {
            onStore(pump) { settings.hintBarStyleOverride.first() } == HintBarStyle.OFF
        }

        // Moving to row 6 (Wallpaper dim) and pressing Star must NOT reset the Hint bar override.
        app.moveFocusDown()
        app.pressStar()
        assertEquals(
            HintBarStyle.OFF,
            onStore(pump) { settings.hintBarStyleOverride.first() },
        )

        // Moving back to row 5 and holding Star resets cleanly on the initial press.
        app.moveFocusUp()
        app.holdStar(repeats = 3)

        app.awaitFamilyHintBarStyle("Compact (Family)")
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })
    }

    @Test
    fun `live family preference change updates Settings while following family`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.COMPACT,
        )

        openSettings()
        selectRow(5)
        app.awaitFamilyHintBarStyle("Compact (Family)")

        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.DARK,
            hintBarStyle = FamilyHintBarStyle.DEFAULT,
        )

        app.awaitFamilyHintBarStyle("Default (Family)")
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })
    }
}
