package com.crowleysimon.launcher.testing.robots.rename

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.dispatchKeyEventPreIme
import com.crowleysimon.launcher.testing.heldKeyEvents
import com.crowleysimon.launcher.testing.robots.ComposeRobot
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Screen
import com.crowleysimon.launcher.ui.screens.rename.RenameScreen
import com.crowleysimon.launcher.ui.screens.rename.RenameViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** Legacy ComponentActivity rule: its window receives the raw keypad events this suite proves. */
@Suppress("DEPRECATION")
class RenameScreenRobot : ComposeRobot<AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>>(
    createAndroidComposeRule<ComponentActivity>(),
) {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var repository: InstalledAppsRepository
    private lateinit var viewModel: RenameViewModel
    private lateinit var navigator: com.crowleysimon.launcher.ui.nav.Navigator
    private lateinit var controller: AppController

    fun setUp() {
        settings = testSettingsStore(context, scope)
        source.entries = listOf(
            AppEntry(
                packageName = CAMERA,
                activityName = "$CAMERA.Main",
                label = "Camera",
                installedLabel = "Camera",
                versionCode = 1L,
                isSystem = false,
                launchIntent = Intent().setClassName(CAMERA, "$CAMERA.Main"),
            ),
        )
        repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope)
        viewModel = RenameViewModel(repository = repository, settings = settings)
    }

    fun tearDown() {
        scope.cancel()
    }

    fun showScreen(packageName: String = CAMERA) {
        navigator = com.crowleysimon.launcher.ui.nav.Navigator().apply { push(Screen.Rename(packageName)) }
        controller = AppController(navigator)
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    RenameScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        // bind() seeds the field, so waiting for the package name is enough.
        waitUntil(TIMEOUT) { viewModel.state.value.packageName == packageName }
        waitForIdle()
    }

    fun setCustomLabel(label: String) = write { settings.setLabel(CAMERA, label) }

    fun assertCurrentNameOpens() {
        assertTextExists(str(R.string.rename_title))
        assertTextExists("  Camera")
        assertTextDisplayed(str(R.string.rename_field))
        assertFieldDisplayed()
        // The header's two leading spaces make the bare name the field alone.
        assertTextDisplayed("Camera")
    }

    fun assertCustomNameOpens() {
        assertTextExists("  Camera")
        assertTextDisplayed("Snap")
    }

    fun assertHintBarIsOnlySaveControl() {
        withCompose {
            onNodeWithTag("rename-save").assertDoesNotExist()
            onNodeWithTag("hint-OK").assertIsDisplayed()
            onAllNodesWithText(str(R.string.hint_save)).assertCountEquals(1)
            onAllNodesWithText(str(R.string.hint_erase)).assertCountEquals(1)
            onNodeWithText(str(R.string.hint_erase)).assertExists()
        }
    }

    fun replaceText(text: String) = withCompose { field().performTextReplacement(text) }

    fun inputText(text: String) = withCompose { field().performTextInput(text) }

    fun clickSaveHint() = withCompose { onNodeWithTag("hint-OK").performClick() }

    fun pressRawOk() = withCompose { onRoot().performKeyInput { pressKey(Key.DirectionCenter) } }

    fun pressRawEnter() = withCompose { onRoot().performKeyInput { pressKey(Key.Enter) } }

    fun awaitHome() = waitUntil(TIMEOUT) { navigator.current == Screen.Home }

    fun customLabel(): String? = runBlocking { settings.labels.first() }[CAMERA]

    fun labels(): Map<String, String> = runBlocking { settings.labels.first() }

    fun awaitCustomLabel(label: String) = waitUntil(TIMEOUT) { customLabel() == label }

    fun sourceLabel(): String = source.entries.single().label

    fun catalogueLabel(): String = repository.entries.value.single().label

    fun installedLabel(): String = viewModel.state.value.installedLabel

    /** Each DOWN/UP pair has its own original uptime and its own idle boundary. */
    fun typeLiteralDigitsPreIme() {
        digitKeyCodes.forEach { keyCode ->
            val downTime = SystemClock.uptimeMillis()
            assertTrue(
                "digit down must be consumed before the IME",
                dispatchPreIme(
                    KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, 0),
                ),
            )
            assertTrue(
                "digit up must be consumed before the IME",
                dispatchPreIme(
                    KeyEvent(downTime, downTime, KeyEvent.ACTION_UP, keyCode, 0),
                ),
            )
        }
    }

    /** DOWN(0), DOWN(1...3), UP(3), still one event per UI turn as before. */
    fun typeHeldDigitsPreIme() {
        digitKeyCodes.forEach { keyCode ->
            heldKeyEvents(keyCode, repeats = 3).forEach { event ->
                assertTrue(
                    "held digit event must be consumed before the IME",
                    dispatchPreIme(event),
                )
            }
        }
    }

    fun assertTextAndSelection(text: String, caret: Int) {
        assertEquals(text, viewModel.state.value.text)
        assertEquals(TextRange(caret), viewModel.state.value.selection)
    }

    fun assertText(text: String) {
        assertEquals(text, viewModel.state.value.text)
    }

    fun assertWholeNameSelected(name: String) {
        val selection = withCompose {
            field().fetchSemanticsNode().config.getOrNull(SemanticsProperties.TextSelectionRange)
        }
        assertEquals(TextRange(0, name.length), selection)
    }

    fun assertEraseHintExists() = assertTextExists(str(R.string.hint_erase))

    fun assertHintsForEmptyField() = withCompose {
        onAllNodesWithText(str(R.string.hint_erase)).assertCountEquals(0)
        onAllNodesWithText(str(R.string.hint_save)).assertCountEquals(1)
    }

    fun hardwareShortcutsEnabled(): Boolean = controller.hardwareShortcutsEnabled

    fun handleDigit(digit: Int): Boolean = controller.handleDigit(digit)

    fun handleStar(): Boolean = controller.handleKey(com.crowleysimon.launcher.ui.nav.HardwareKey.Star)

    fun assertMissingAppOpens() {
        assertTextExists(str(R.string.rename_title))
        assertTextExists("  com.a.gone")
        withCompose { onNodeWithTag("hint-OK").assertIsDisplayed() }
    }

    private fun assertFieldDisplayed() = withCompose { field().assertIsDisplayed() }

    private fun assertTextExists(text: String) = withCompose { onNodeWithText(text).assertExists() }

    private fun assertTextDisplayed(text: String) = withCompose { onNodeWithText(text).assertIsDisplayed() }

    private fun field() = composeRule.onNode(hasSetTextAction())

    /** Sends one event through the real pre-IME path, idling before the next event. */
    private fun dispatchPreIme(event: KeyEvent): Boolean {
        val consumed = composeRule.runOnUiThread {
            composeRule.activity.dispatchKeyEventPreIme(event)
        }
        waitForIdle()
        return consumed
    }

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun write(block: suspend () -> Unit) = runBlocking { block() }

    private companion object {
        const val CAMERA = "com.a.camera"
        const val TIMEOUT = 5_000L

        val digitKeyCodes: List<Int> = listOf(
            KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2,
            KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_5,
            KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_8,
            KeyEvent.KEYCODE_9,
        )
    }
}
