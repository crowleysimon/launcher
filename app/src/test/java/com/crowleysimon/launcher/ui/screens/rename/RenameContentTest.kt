package com.crowleysimon.launcher.ui.screens.rename

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextRange
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RenameContentTest {
    @get:Rule val compose = createComposeRule()

    private fun setContent(
        state: RenameUiState = RenameUiState(installedLabel = "Camera", text = "Cam"),
        onTextChange: (String) -> Unit = {},
        onSelectionChange: (TextRange) -> Unit = {},
        onSave: () -> Unit = {},
        onCancel: () -> Unit = {},
    ) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    RenameContent(
                        state = state,
                        onTextChange = onTextChange,
                        onSelectionChange = onSelectionChange,
                        onSave = onSave,
                        onCancel = onCancel,
                    )
                }
            }
        }
    }

    @Test
    fun `renders the title, the name and the installed name`() {
        setContent()

        compose.onNodeWithText("Rename app").assertExists()
        compose.onNodeWithText("Cam").assertExists()
        compose.onNodeWithText("Camera", substring = true).assertExists()
    }

    @Test
    fun `the hint bar is the only save control and it reports save`() {
        var saves = 0
        setContent(onSave = { saves++ })

        // The old Save row was unreachable by the D-pad and ate the field's
        // height above the keyboard. The tappable OK Save hint is the one save
        // control, and it still commits.
        compose.onNodeWithTag("rename-save").assertDoesNotExist()
        compose.onAllNodesWithText("Save").assertCountEquals(1)
        compose.onNodeWithTag("hint-OK").performClick()
        compose.runOnIdle { assertEquals(1, saves) }
    }

    @Test
    fun `tapping the Back hint erases the last character and clamps the selection`() {
        var text = "Cam"
        var selection = TextRange(0, 3)
        setContent(
            state = RenameUiState(installedLabel = "Camera", text = text, selection = selection),
            onTextChange = { text = it },
            onSelectionChange = { selection = it },
        )

        // The bar advertises Back Erase while the field has text, so tapping
        // that hint must drop the last character just like the IME Back key.
        compose.onNodeWithTag("hint-Back").performClick()

        compose.runOnIdle {
            assertEquals("Ca", text)
            assertEquals(TextRange(0, 2), selection)
        }
    }

    @Test
    fun `the hint bar offers only save when the field is empty`() {
        // Empty field: normal Back pops, so the bar shows only OK Save. While
        // the field has text Back belongs to the IME and reads Erase.
        setContent(state = RenameUiState(installedLabel = "Camera", text = ""))

        // The OK Save hint is the only Save; no Back hint is shown.
        compose.onAllNodesWithText("Save").assertCountEquals(1)
        compose.onNodeWithText("Cancel").assertDoesNotExist()
        compose.onNodeWithText("Erase").assertDoesNotExist()
    }
}
