package com.crowleysimon.launcher.ui.screens.rename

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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasSetTextAction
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
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.dispatchKeyEventPreIme
import com.crowleysimon.launcher.testing.heldKeyEvents
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.HardwareKey
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

/**
 * The real [RenameScreen]: the field must open on the current label with the
 * whole name selected, saving must reach the store, and the screen must hold
 * the hardware shortcuts off so the IME gets the keypad.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h640dp")
class RenameScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()

    // `createAndroidComposeRule` (non-`v2`) is deprecated in favour of
    // `junit4.v2.createAndroidComposeRule`, but the v2 rule does not deliver
    // key input to the window (as in DialogKeysFlowTest), so the deprecation
    // is knowingly accepted until v2 can route those keys.
    @Suppress("DEPRECATION")
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var repository: InstalledAppsRepository
    private lateinit var viewModel: RenameViewModel
    private lateinit var navigator: Navigator
    private lateinit var controller: AppController

    @Before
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

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun setContent(packageName: String = CAMERA) {
        navigator = Navigator().apply { push(Screen.Rename(packageName)) }
        controller = AppController(navigator)
        compose.setContent {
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
        compose.waitUntil(TIMEOUT) { viewModel.state.value.packageName == packageName }
        compose.waitForIdle()
    }

    @Test
    fun `the field opens on the current name under the installed one`() {
        setContent()

        compose.onNodeWithText(str(R.string.rename_title)).assertExists()
        compose.onNodeWithText("  Camera").assertExists()
        compose.onNodeWithText(str(R.string.rename_field)).assertIsDisplayed()
        field().assertIsDisplayed()
        // The header spells the same word with two leading spaces, so an exact
        // match on the bare name can only be the field.
        compose.onNodeWithText("Camera").assertIsDisplayed()
    }

    @Test
    fun `an already renamed app opens on its custom name`() {
        write { settings.setLabel(CAMERA, "Snap") }
        setContent()

        // The header shows the installed name, the field the custom one.
        compose.onNodeWithText("  Camera").assertExists()
        compose.onNodeWithText("Snap").assertIsDisplayed()
    }

    @Test
    fun `the hint bar is the only save control`() {
        setContent()

        // The unreachable Save row is gone, leaving the tappable OK Save hint
        // as the screen's one save control.
        compose.onNodeWithTag("rename-save").assertDoesNotExist()
        compose.onNodeWithTag("hint-OK").assertIsDisplayed()
        // "Save" is only the hint now. The prefilled name leaves the field
        // non-empty, so the one Back hint reads Erase, not Cancel.
        compose.onAllNodesWithText(str(R.string.hint_save)).assertCountEquals(1)
        compose.onAllNodesWithText(str(R.string.hint_erase)).assertCountEquals(1)
        compose.onNodeWithText(str(R.string.hint_erase)).assertExists()
    }

    @Test
    fun `typing and saving stores the custom label and goes back`() {
        setContent()

        field().performTextReplacement("Snap")
        compose.onNodeWithTag("hint-OK").performClick()
        compose.waitUntil(TIMEOUT) { navigator.current == Screen.Home }

        assertEquals("Snap", runBlocking { settings.labels.first() }[CAMERA])
    }

    @Test
    fun `a raw hardware OK saves the typed name`() {
        setContent()

        // Shortcuts are off and the hint bar takes no focus, so hardware OK
        // reaches the screen as a plain key event. It must still save.
        field().performTextReplacement("Snap")
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitUntil(TIMEOUT) { navigator.current == Screen.Home }

        assertEquals("Snap", runBlocking { settings.labels.first() }[CAMERA])
    }

    @Test
    fun `a raw hardware Enter saves the typed name`() {
        setContent()

        field().performTextReplacement("Snap")
        compose.onRoot().performKeyInput { pressKey(Key.Enter) }
        compose.waitUntil(TIMEOUT) { navigator.current == Screen.Home }

        assertEquals("Snap", runBlocking { settings.labels.first() }[CAMERA])
    }

    @Test
    fun keypadDigitsTypeLiterallyAndAHeldDigitAppendsOnce() {
        // Pinned through the real field rather than a direct call to
        // `literalDigit`: the proof runner reverts the production change and
        // recompiles these tests, so a test naming the new function would fail
        // to build before it could fail as a test.
        setContent()

        // Drive the pre-IME stage that ViewRootImpl runs before TT9 gets the
        // key. An IME consumes any digit that reaches it, so these must be
        // consumed before the keyboard and still type the literal digit.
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
        assertEquals("0123456789", viewModel.state.value.text)
        assertEquals(TextRange(10), viewModel.state.value.selection)

        // A real hold is DOWN(0), DOWN(1...), UP: without consuming the
        // repeats and appending only on the initial press, the field would
        // take one digit per repeat instead of one per key.
        field().performTextReplacement("")
        compose.waitForIdle()
        digitKeyCodes.forEach { keyCode ->
            heldKeyEvents(keyCode, repeats = 3).forEach { event ->
                assertTrue(
                    "held digit event must be consumed before the IME",
                    dispatchPreIme(event),
                )
            }
        }
        assertEquals("0123456789", viewModel.state.value.text)
    }

    /** Sends [event] through the pre-IME path a real IME sits behind. */
    private fun dispatchPreIme(event: KeyEvent): Boolean {
        val consumed = compose.runOnUiThread {
            compose.activity.dispatchKeyEventPreIme(event)
        }
        compose.waitForIdle()
        return consumed
    }

    @Test
    fun `the field opens with the whole name selected`() {
        setContent()

        // bind() seeds the selection over the full prefill, so the first key
        // the IME delivers replaces the old name instead of splicing into it:
        // a keypad-only handset has no visible caret to aim.
        assertEquals(
            TextRange(0, "Camera".length),
            field().fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.TextSelectionRange),
        )
    }

    @Test
    fun `typing replaces the opened name rather than splicing into it`() {
        setContent()

        // The IME swaps the seeded selection for the typed text, so the name
        // is what was typed, not the typed letters glued in front of the old
        // label.
        field().performTextInput("Snap")
        compose.waitForIdle()

        assertEquals("Snap", viewModel.state.value.text)
    }

    @Test
    fun `an empty field is treated as reset, not as a blank name`() {
        setContent()

        field().performTextReplacement("")
        compose.onNodeWithTag("hint-OK").performClick()
        compose.waitUntil(TIMEOUT) { navigator.current == Screen.Home }

        assertEquals(emptyMap<String, String>(), runBlocking { settings.labels.first() })
    }

    @Test
    fun `the back hint shows erase while the field has text and disappears when empty`() {
        write { settings.setLabel(CAMERA, "Snap") }
        setContent()

        // The IME owns Back while the field has text — each press erases one
        // character — so the Back hint reads Erase.
        compose.onNodeWithText(str(R.string.hint_erase)).assertExists()

        // Emptying the field hands Back to LauncherRoot's BackHandler (normal
        // Back), so the non-obvious Erase hint disappears.
        field().performTextReplacement("")
        compose.onAllNodesWithText(str(R.string.hint_erase)).assertCountEquals(0)
        compose.onAllNodesWithText(str(R.string.hint_save)).assertCountEquals(1)
    }

    @Test
    fun `the screen holds the hardware shortcuts off for the keyboard`() {
        setContent()

        // The IME owns the keypad while renaming: family section 1.
        assertFalse(controller.hardwareShortcutsEnabled)
        assertFalse(controller.handleDigit(5))
        assertFalse(controller.handleKey(HardwareKey.Star))
    }

    @Test
    fun `an app that is not installed still offers an editable field`() {
        setContent("com.a.gone")

        compose.onNodeWithText(str(R.string.rename_title)).assertExists()
        compose.onNodeWithText("  com.a.gone").assertExists()
        compose.onNodeWithTag("hint-OK").assertIsDisplayed()
    }

    @Test
    fun `a saved name is shown by the catalogue, not by the fake source`() {
        setContent()

        field().performTextReplacement("Snap")
        compose.onNodeWithTag("hint-OK").performClick()
        compose.waitUntil(TIMEOUT) { runBlocking { settings.labels.first() }[CAMERA] == "Snap" }

        // The package manager still reports "Camera"; only the store overrides it,
        // and the header still names the installed label.
        assertEquals("Camera", source.entries.single().label)
        assertEquals("Snap", repository.entries.value.single().label)
        assertEquals("Camera", viewModel.state.value.installedLabel)
    }

    /** The only editable node on the screen. */
    private fun field() = compose.onNode(hasSetTextAction())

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
