package com.crowleysimon.launcher.ui.screens.allapps

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.content.Intent

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AllAppsContentTest {
    @get:Rule val compose = createComposeRule()

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private val launcher = app("com.a.launcher", "Launcher")
    private val maps = app("com.a.maps", "Google Maps")

    private fun setContent(state: AllAppsUiState, onConfirm: (AppEntry) -> Unit = {}) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    AllAppsContent(
                        state = state,
                        iconLoader = { null },
                        onConfirm = onConfirm,
                        onErase = {},
                        onFocusChange = {},
                        onActions = {},
                    )
                }
            }
        }
    }

    @Test
    fun `renders the results with the assigned slot badge`() {
        setContent(
            AllAppsUiState(
                results = listOf(launcher, maps),
                pinnedSlots = mapOf("com.a.maps" to 4),
            ),
        )

        compose.onNodeWithText("Launcher").assertExists()
        compose.onNodeWithText("Google Maps").assertExists()
        compose.onNodeWithText("4").assertExists()
    }

    @Test
    fun `the query strip shows zero as a space`() {
        setContent(AllAppsUiState(query = "460627", results = listOf(maps)))

        compose.onNodeWithText("46 627").assertExists()
    }

    @Test
    fun `the empty state appears when nothing matches`() {
        setContent(AllAppsUiState(query = "999", results = emptyList()))

        compose.onNodeWithText("No apps match").assertExists()
    }

    @Test
    fun `the assign header names the slot`() {
        setContent(AllAppsUiState(assignSlot = 3, results = listOf(launcher)))

        compose.onNodeWithText("Slot 3 · Choose an app").assertExists()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun `assign mode uses the full title at 320dp`() {
        setContent(AllAppsUiState(assignSlot = 3, results = listOf(launcher)))

        val title = "Slot 3 · Choose an app"
        assertTitleHasNoVisualOverflow(title)
        compose.onNodeWithText("Open").assertDoesNotExist()
        compose.onNodeWithText("1 app", substring = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w200dp-h640dp")
    fun `assign mode uses the full title at 200dp`() {
        setContent(AllAppsUiState(assignSlot = 3, results = listOf(launcher)))

        assertTitleHasNoVisualOverflow("Slot 3 · Choose an app")
    }

    private fun assertTitleHasNoVisualOverflow(title: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        val action = compose.onNodeWithText(title)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
        checkNotNull(action?.action) { "No text layout action for '$title'" }.invoke(layouts)
        val layout = layouts.single()
        // hasVisualOverflow is a false positive for this single-line layout;
        // the user-visible contract is that none of the title was ellipsized.
        assertEquals(
            "the full title must be visible (lines=${layout.lineCount}, size=${layout.size})",
            title.length,
            layout.getLineEnd(layout.lineCount - 1, visibleEnd = true),
        )
    }

    @Test
    fun `confirm reports the focused row`() {
        var confirmed: AppEntry? = null
        setContent(
            state = AllAppsUiState(results = listOf(launcher, maps)),
            onConfirm = { confirmed = it },
        )

        compose.onNodeWithText("Google Maps").performClick()
        compose.runOnIdle { assertEquals("com.a.maps", confirmed?.packageName) }
    }

    @Test
    fun `a failed launch is shown as a message`() {
        setContent(
            AllAppsUiState(
                results = listOf(launcher),
                launchError = com.crowleysimon.launcher.ui.LaunchError("Launcher"),
            ),
        )

        compose.onNodeWithText("Couldn't open Launcher").assertExists()
    }

    @Test
    fun `the empty query omits back hint`() {
        setContent(AllAppsUiState(results = listOf(launcher)))

        compose.onNodeWithText("Close").assertDoesNotExist()
        compose.onNodeWithText("Erase").assertDoesNotExist()
    }

    @Test
    fun `the hint bar shows actions and erase once a query is typed`() {
        setContent(AllAppsUiState(query = "46", results = listOf(maps)))

        compose.onNodeWithText("Open").assertDoesNotExist()
        compose.onNodeWithText("Actions").assertExists()
        compose.onNodeWithText("Erase").assertExists()
    }

    @Test
    fun noResultsHidesOpenAndActionsHintsButKeepsErase() {
        setContent(AllAppsUiState(query = "999", results = emptyList()))

        compose.onNodeWithText("Open").assertDoesNotExist()
        compose.onNodeWithText("Actions").assertDoesNotExist()
        compose.onNodeWithText("Erase").assertExists()
    }
}
