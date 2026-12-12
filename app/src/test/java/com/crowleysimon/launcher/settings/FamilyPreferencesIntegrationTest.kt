package com.crowleysimon.launcher.settings

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.family.ui.components.FamilyHintBarStyle
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.family.ui.prefs.FamilyPreferences
import com.crowleysimon.family.ui.prefs.FamilyPreferencesContract
import com.crowleysimon.family.ui.prefs.FamilyThemeMode
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeFamilyPreferencesSource
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.launcher.ui.screens.settings.SettingsContent
import com.crowleysimon.launcher.ui.screens.settings.SettingsUiState
import com.crowleysimon.launcher.ui.screens.settings.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class FamilyPreferencesIntegrationTest {
    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule val mainRule = MainDispatcherRule(mainDispatcher)
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore

    @Before
    fun setUp() {
        settings = testSettingsStore(context, scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `resolution falls back to defaults, reflects family, and lets local override win`() {
        assertEquals(HintBarStyle.DEFAULT, resolveHintBarStyle(null, null))
        assertEquals(FamilyThemeMode.SYSTEM, resolveThemeMode(null, null))

        val family = FamilyPreferences(
            themeMode = FamilyThemeMode.DARK,
            hintBarStyle = FamilyHintBarStyle.COMPACT,
        )
        assertEquals(HintBarStyle.COMPACT, resolveHintBarStyle(null, family))
        assertEquals(FamilyThemeMode.DARK, resolveThemeMode(null, family))

        assertEquals(HintBarStyle.OFF, resolveHintBarStyle(HintBarStyle.OFF, family))
        assertEquals(FamilyThemeMode.LIGHT, resolveThemeMode(FamilyThemeMode.LIGHT, family))
    }

    @Test
    fun `AndroidFamilyPreferencesSource reflects provider when installed`() = runBlocking {
        val source = AndroidFamilyPreferencesSource(context)
        assertNull(source.preferences.first())

        Robolectric.buildContentProvider(FakeFamilyPrefsProvider::class.java)
            .create(FamilyPreferencesContract.AUTHORITY)
        FakeFamilyPrefsProvider.theme = "DARK"
        FakeFamilyPrefsProvider.hint = "OFF"

        assertEquals(
            FamilyPreferences(
                themeMode = FamilyThemeMode.DARK,
                hintBarStyle = FamilyHintBarStyle.OFF,
            ),
            source.preferences.first(),
        )
    }

    @Test
    fun `SettingsViewModel follows family, allows local override, and resets to follow family`() =
        runTest(mainDispatcher) {
            val familySource = FakeFamilyPreferencesSource(
                FamilyPreferences(
                    themeMode = FamilyThemeMode.DARK,
                    hintBarStyle = FamilyHintBarStyle.COMPACT,
                ),
            )
            val vm = SettingsViewModel(
                role = FakeHomeRole(),
                settings = settings,
                access = FakeNotificationAccess(),
                launcher = FakeAppLauncher(),
                familyPreferences = familySource,
            )
            runCurrent()

            // Following family: effective style is COMPACT, no local override stored.
            assertEquals(HintBarStyle.COMPACT, vm.state.value.hintBarStyle)
            assertTrue(vm.state.value.hintBarFollowsFamily)
            assertFalse(vm.state.value.canResetHintBarToFamily)
            assertNull(settings.hintBarStyleOverride.first())

            // Cycling from COMPACT -> OFF saves local override.
            vm.cycleHintBarStyle(1)
            runCurrent()
            assertEquals(HintBarStyle.OFF, vm.state.value.hintBarStyle)
            assertFalse(vm.state.value.hintBarFollowsFamily)
            assertTrue(vm.state.value.canResetHintBarToFamily)
            assertEquals(HintBarStyle.OFF, settings.hintBarStyleOverride.first())

            // Family changes underneath do not clobber local override.
            familySource.flow.value = FamilyPreferences(
                themeMode = FamilyThemeMode.LIGHT,
                hintBarStyle = FamilyHintBarStyle.DEFAULT,
            )
            runCurrent()
            assertEquals(HintBarStyle.OFF, vm.state.value.hintBarStyle)

            // Resetting returns to following family.
            vm.resetHintBarStyle()
            runCurrent()
            assertNull(settings.hintBarStyleOverride.first())
            assertEquals(HintBarStyle.DEFAULT, vm.state.value.hintBarStyle)
            assertTrue(vm.state.value.hintBarFollowsFamily)
            assertFalse(vm.state.value.canResetHintBarToFamily)
        }

    @Test
    fun `SettingsContent shows family label and Follow family reset hint when overridden`() {
        var resetCalled = false
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides FamilyHintBarStyle.DEFAULT) {
                    SettingsContent(
                        state = SettingsUiState(
                            hintBarStyle = HintBarStyle.COMPACT,
                            hintBarFollowsFamily = false,
                            canResetHintBarToFamily = true,
                        ),
                        onActivate = {},
                        onCycleStyle = {},
                        onCycleDim = {},
                        onClose = {},
                        onResetStyle = { resetCalled = true },
                    )
                }
            }
        }

        // Move focus to row 5 ("Hint bar").
        repeat(4) {
            compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Follow family").assertExists()
        compose.onNodeWithText("Follow family").performClick()
        compose.runOnIdle { assertTrue(resetCalled) }
    }

    @Test
    fun `SettingsContent hardware Star resets Hint bar via AppController when row 4 is selected`() {
        var resetCalled = false
        val nav = com.crowleysimon.launcher.ui.nav.Navigator().apply {
            push(com.crowleysimon.launcher.ui.nav.Screen.Settings)
        }
        val controller = com.crowleysimon.launcher.ui.nav.AppController(nav)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides FamilyHintBarStyle.DEFAULT) {
                    SettingsContent(
                        state = SettingsUiState(
                            hintBarStyle = HintBarStyle.COMPACT,
                            hintBarFollowsFamily = false,
                            canResetHintBarToFamily = true,
                        ),
                        onActivate = {},
                        onCycleStyle = {},
                        onCycleDim = {},
                        onClose = {},
                        onResetStyle = { resetCalled = true },
                        controller = controller,
                    )
                }
            }
        }

        // On row 0, Star is not consumed.
        assertFalse(controller.handleKey(com.crowleysimon.launcher.ui.nav.HardwareKey.Star))
        assertFalse(resetCalled)

        // Move focus to row 4 ("Hint bar"), then dispatch hardware Star.
        repeat(4) {
            compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        }
        compose.waitForIdle()
        assertTrue(controller.handleKey(com.crowleysimon.launcher.ui.nav.HardwareKey.Star))
        assertTrue(resetCalled)
    }

    class FakeFamilyPrefsProvider : ContentProvider() {
        companion object {
            var theme: String = "SYSTEM"
            var hint: String = "DEFAULT"
        }

        override fun onCreate(): Boolean = true
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor = MatrixCursor(FamilyPreferencesContract.PROJECTION).apply {
            addRow(arrayOf(theme, hint))
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}
