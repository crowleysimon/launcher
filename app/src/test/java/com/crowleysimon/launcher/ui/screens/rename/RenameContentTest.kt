package com.crowleysimon.launcher.ui.screens.rename

import androidx.compose.ui.text.TextRange
import com.crowleysimon.launcher.testing.robots.rename.RenameContentRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RenameContentTest {
    @get:Rule val rename = RenameContentRobot()

    @Test
    fun `renders the title, the name and the installed name`() {
        rename.showContent()

        rename.assertTextExists("Rename app")
        rename.assertTextExists("Cam")
        rename.assertTextExists("Camera", substring = true)
    }

    @Test
    fun `the hint bar is the only save control and it reports save`() {
        var saves = 0
        rename.showContent(onSave = { saves++ })

        // The old Save row was unreachable by the D-pad and ate the field's
        // height above the keyboard. The tappable OK Save hint is the one save
        // control, and it still commits.
        rename.assertSaveRowAbsent()
        rename.assertTextCount("Save", 1)
        rename.clickSaveHint()
        rename.runOnIdle { assertEquals(1, saves) }
    }

    @Test
    fun `tapping the Back hint erases the last character and clamps the selection`() {
        var text = "Cam"
        var selection = TextRange(0, 3)
        rename.showContent(
            state = RenameUiState(installedLabel = "Camera", text = text, selection = selection),
            onTextChange = { text = it },
            onSelectionChange = { selection = it },
        )

        // The bar advertises Back Erase while the field has text, so tapping
        // that hint must drop the last character just like the IME Back key.
        rename.clickBackHint()

        rename.runOnIdle {
            assertEquals("Ca", text)
            assertEquals(TextRange(0, 2), selection)
        }
    }

    @Test
    fun `the hint bar offers only save when the field is empty`() {
        // Empty field: normal Back pops, so the bar shows only OK Save. While
        // the field has text Back belongs to the IME and reads Erase.
        rename.showContent(state = RenameUiState(installedLabel = "Camera", text = ""))

        // The OK Save hint is the only Save; no Back hint is shown.
        rename.assertTextCount("Save", 1)
        rename.assertTextAbsent("Cancel")
        rename.assertTextAbsent("Erase")
    }
}
