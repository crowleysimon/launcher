package com.crowleysimon.launcher.ui.screens.rename

import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.robots.rename.RenameScreenRobot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @get:Rule val rename = RenameScreenRobot()

    @Before
    fun setUp() {
        rename.setUp()
    }

    @After
    fun tearDown() {
        rename.tearDown()
    }

    @Test
    fun `the field opens on the current name under the installed one`() {
        rename.showScreen()

        rename.assertCurrentNameOpens()
    }

    @Test
    fun `an already renamed app opens on its custom name`() {
        rename.setCustomLabel("Snap")
        rename.showScreen()

        // The header shows the installed name, the field the custom one.
        rename.assertCustomNameOpens()
    }

    @Test
    fun `the hint bar is the only save control`() {
        rename.showScreen()

        // The unreachable Save row is gone, leaving the tappable OK Save hint
        // as the screen's one save control.
        rename.assertHintBarIsOnlySaveControl()
    }

    @Test
    fun `typing and saving stores the custom label and goes back`() {
        rename.showScreen()

        rename.replaceText("Snap")
        rename.clickSaveHint()
        rename.awaitHome()

        assertEquals("Snap", rename.customLabel())
    }

    @Test
    fun `a raw hardware OK saves the typed name`() {
        rename.showScreen()

        // Shortcuts are off and the hint bar takes no focus, so hardware OK
        // reaches the screen as a plain key event. It must still save.
        rename.replaceText("Snap")
        rename.pressRawOk()
        rename.awaitHome()

        assertEquals("Snap", rename.customLabel())
    }

    @Test
    fun `a raw hardware Enter saves the typed name`() {
        rename.showScreen()

        rename.replaceText("Snap")
        rename.pressRawEnter()
        rename.awaitHome()

        assertEquals("Snap", rename.customLabel())
    }

    @Test
    fun keypadDigitsTypeLiterallyAndAHeldDigitAppendsOnce() {
        // Pinned through the real field rather than a direct call to
        // `literalDigit`: the proof runner reverts the production change and
        // recompiles these tests, so a test naming the new function would fail
        // to build before it could fail as a test.
        rename.showScreen()

        // Drive the pre-IME stage that ViewRootImpl runs before TT9 gets the
        // key. An IME consumes any digit that reaches it, so these must be
        // consumed before the keyboard and still type the literal digit.
        rename.typeLiteralDigitsPreIme()
        rename.assertTextAndSelection("0123456789", caret = 10)

        // A real hold is DOWN(0), DOWN(1...), UP: without consuming the
        // repeats and appending only on the initial press, the field would
        // take one digit per repeat instead of one per key.
        rename.replaceText("")
        rename.waitForIdle()
        rename.typeHeldDigitsPreIme()
        rename.assertText("0123456789")
    }

    @Test
    fun `the field opens with the whole name selected`() {
        rename.showScreen()

        // bind() seeds the selection over the full prefill, so the first key
        // the IME delivers replaces the old name instead of splicing into it:
        // a keypad-only handset has no visible caret to aim.
        rename.assertWholeNameSelected("Camera")
    }

    @Test
    fun `typing replaces the opened name rather than splicing into it`() {
        rename.showScreen()

        // The IME swaps the seeded selection for the typed text, so the name
        // is what was typed, not the typed letters glued in front of the old
        // label.
        rename.inputText("Snap")
        rename.waitForIdle()

        rename.assertText("Snap")
    }

    @Test
    fun `an empty field is treated as reset, not as a blank name`() {
        rename.showScreen()

        rename.replaceText("")
        rename.clickSaveHint()
        rename.awaitHome()

        assertEquals(emptyMap<String, String>(), rename.labels())
    }

    @Test
    fun `the back hint shows erase while the field has text and disappears when empty`() {
        rename.setCustomLabel("Snap")
        rename.showScreen()

        // The IME owns Back while the field has text — each press erases one
        // character — so the Back hint reads Erase.
        rename.assertEraseHintExists()

        // Emptying the field hands Back to LauncherRoot's BackHandler (normal
        // Back), so the non-obvious Erase hint disappears.
        rename.replaceText("")
        rename.assertHintsForEmptyField()
    }

    @Test
    fun `the screen holds the hardware shortcuts off for the keyboard`() {
        rename.showScreen()

        // The IME owns the keypad while renaming: family section 1.
        assertFalse(rename.hardwareShortcutsEnabled())
        assertFalse(rename.handleDigit(5))
        assertFalse(rename.handleStar())
    }

    @Test
    fun `an app that is not installed still offers an editable field`() {
        rename.showScreen("com.a.gone")

        rename.assertMissingAppOpens()
    }

    @Test
    fun `a saved name is shown by the catalogue, not by the fake source`() {
        rename.showScreen()

        rename.replaceText("Snap")
        rename.clickSaveHint()
        rename.awaitCustomLabel("Snap")

        // The package manager still reports "Camera"; only the store overrides it,
        // and the header still names the installed label.
        assertEquals("Camera", rename.sourceLabel())
        assertEquals("Snap", rename.catalogueLabel())
        assertEquals("Camera", rename.installedLabel())
    }
}
