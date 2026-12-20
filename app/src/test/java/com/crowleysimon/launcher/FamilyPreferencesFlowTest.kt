package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.crowleysimon.family.ui.components.FamilyHintBarStyle
import com.crowleysimon.family.ui.prefs.FamilyPreferences
import com.crowleysimon.family.ui.prefs.FamilyThemeMode
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.heldKeyEvents
import com.crowleysimon.launcher.testing.onStore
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
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { composeRule.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.example.camera", "Camera"),
        )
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

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    private fun dispatchHeld(keyCode: Int, repeats: Int = 3) {
        for (event in heldKeyEvents(keyCode, repeats = repeats)) {
            composeRule.runOnUiThread { composeRule.activity.dispatchKeyEvent(event) }
            composeRule.waitForIdle()
        }
    }

    private fun pressBack() {
        composeRule.activityRule.scenario.onActivity {
            it.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }

    private fun openSettings() {
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)
    }

    private fun selectRow(screenRow: Int) {
        repeat(screenRow - 1) { dispatch(KeyEvent.KEYCODE_DPAD_DOWN) }
    }

    @Test
    fun `family hint bar Off hides Home hints and Settings shows family suffix without reset hint`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.OFF,
        )

        // With family preference OFF and no local override, Home hides its HintBar.
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("All apps").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onAllNodesWithText("More").assertCountEquals(0)
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })

        openSettings()
        selectRow(5)

        composeRule.waitUntilExactlyOneExists(hasText("Off (Family)"), 5_000)
        composeRule.onAllNodesWithText("Follow family").assertCountEquals(0)
    }

    @Test
    fun `local hint bar override supersedes family preference and star key resets back to family`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.OFF,
        )
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("All apps").fetchSemanticsNodes().isEmpty()
        }

        // Open Settings and override Hint bar locally from OFF -> DEFAULT.
        openSettings()
        selectRow(5)
        composeRule.waitUntilExactlyOneExists(hasText("Off (Family)"), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT)

        composeRule.waitUntilExactlyOneExists(hasText("Follow family"), 5_000)
        assertEquals(
            HintBarStyle.DEFAULT,
            onStore(pump) { settings.hintBarStyleOverride.first() },
        )

        // Returning to Home shows the HintBar again because the local override wins.
        pressBack()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("All apps"), 5_000)

        // Back in Settings row 5, hardware Star resets to following family preferences.
        openSettings()
        selectRow(5)
        composeRule.waitUntilExactlyOneExists(hasText("Follow family"), 5_000)

        dispatch(KeyEvent.KEYCODE_STAR)

        composeRule.waitUntilExactlyOneExists(hasText("Off (Family)"), 5_000)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Follow family").fetchSemanticsNodes().isEmpty()
        }
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })

        // Returning to Home hides the HintBar again now that family preference is restored.
        pressBack()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("All apps").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun `held star on Hint bar row resets once cleanly and star on other Settings rows does not reset`() {
        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.SYSTEM,
            hintBarStyle = FamilyHintBarStyle.COMPACT,
        )

        openSettings()
        selectRow(5)
        composeRule.waitUntilExactlyOneExists(hasText("Compact (Family)"), 5_000)

        // Override locally: COMPACT -> OFF.
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.waitUntil(5_000) {
            onStore(pump) { settings.hintBarStyleOverride.first() } == HintBarStyle.OFF
        }

        // Moving to row 6 (Wallpaper dim) and pressing Star must NOT reset the Hint bar override.
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_STAR)
        assertEquals(
            HintBarStyle.OFF,
            onStore(pump) { settings.hintBarStyleOverride.first() },
        )

        // Moving back to row 5 and holding Star resets cleanly on the initial press.
        dispatch(KeyEvent.KEYCODE_DPAD_UP)
        dispatchHeld(KeyEvent.KEYCODE_STAR, repeats = 3)

        composeRule.waitUntilExactlyOneExists(hasText("Compact (Family)"), 5_000)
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
        composeRule.waitUntilExactlyOneExists(hasText("Compact (Family)"), 5_000)

        TestDoubles.familyPreferences.flow.value = FamilyPreferences(
            themeMode = FamilyThemeMode.DARK,
            hintBarStyle = FamilyHintBarStyle.DEFAULT,
        )

        composeRule.waitUntilExactlyOneExists(hasText("Default (Family)"), 5_000)
        assertNull(onStore(pump) { settings.hintBarStyleOverride.first() })
    }
}
