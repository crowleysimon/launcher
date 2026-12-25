package com.crowleysimon.launcher.testing.robots.rename

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextRange
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.screens.rename.RenameContent
import com.crowleysimon.launcher.ui.screens.rename.RenameUiState

class RenameContentRobot : ScreenTestHarness() {
    fun showContent(
        state: RenameUiState = RenameUiState(installedLabel = "Camera", text = "Cam"),
        onTextChange: (String) -> Unit = {},
        onSelectionChange: (TextRange) -> Unit = {},
        onSave: () -> Unit = {},
        onCancel: () -> Unit = {},
    ) {
        setContent {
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

    fun assertTextExists(text: String, substring: Boolean = false) = withCompose {
        onNodeWithText(text, substring = substring).assertExists()
    }

    fun assertTextCount(text: String, count: Int) = withCompose {
        onAllNodesWithText(text).assertCountEquals(count)
    }

    fun assertTextAbsent(text: String) = withCompose { onNodeWithText(text).assertDoesNotExist() }

    fun assertSaveRowAbsent() = withCompose { onNodeWithTag("rename-save").assertDoesNotExist() }

    fun clickSaveHint() = withCompose { onNodeWithTag("hint-OK").performClick() }

    fun clickBackHint() = withCompose { onNodeWithTag("hint-Back").performClick() }
}
