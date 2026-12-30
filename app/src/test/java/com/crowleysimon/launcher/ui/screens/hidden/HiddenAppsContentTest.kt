package com.crowleysimon.launcher.ui.screens.hidden

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import android.content.Intent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HiddenAppsContentTest {
    @get:Rule val compose = createComposeRule()

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun setContent(state: HiddenAppsUiState, onUnhide: (AppEntry) -> Unit = {}) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HiddenAppsContent(
                        state = state,
                        iconLoader = { null },
                        onUnhide = onUnhide,
                        onClose = {},
                    )
                }
            }
        }
    }

    @Test
    fun `rows show the hidden app labels`() {
        setContent(HiddenAppsUiState(apps = listOf(app("com.a.maps", "Maps"))))

        compose.onNodeWithText("Maps").assertExists()
    }

    @Test
    fun `the empty state appears when nothing is hidden`() {
        setContent(HiddenAppsUiState(apps = emptyList()))

        compose.onNodeWithText("No hidden apps").assertExists()
    }

    @Test
    fun emptyStateHidesHintBarAndInsetsTheMessage() {
        setContent(HiddenAppsUiState(apps = emptyList()))

        compose.onNodeWithText("Unhide").assertDoesNotExist()
        compose.onNodeWithText("Close").assertDoesNotExist()
        val message = compose.onNodeWithText("No hidden apps").getUnclippedBoundsInRoot()
        assertTrue("the empty message started at ${message.left}", message.left >= 12.dp)
    }

    @Test
    fun unhidingTheLastAppHidesTheHintBar() {
        var apps by mutableStateOf(listOf(app("com.a.maps", "Maps")))
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HiddenAppsContent(
                        state = HiddenAppsUiState(apps = apps),
                        iconLoader = { null },
                        onUnhide = { apps = emptyList() },
                        onClose = {},
                    )
                }
            }
        }

        compose.onNodeWithText("OK").assertExists()
        compose.onNodeWithText("Unhide").assertExists()
        compose.onNodeWithText("Unhide").performClick()

        compose.onNodeWithText("OK").assertDoesNotExist()
        compose.onNodeWithText("Unhide").assertDoesNotExist()
        compose.onNodeWithText("Close").assertDoesNotExist()
    }

    @Test
    fun `confirming a row reports the app`() {
        var unhidden: String? = null
        setContent(
            state = HiddenAppsUiState(apps = listOf(app("com.a.maps", "Maps"))),
            onUnhide = { unhidden = it.packageName },
        )

        compose.onNodeWithText("Maps").performClick()
        compose.runOnIdle { assertEquals("com.a.maps", unhidden) }
    }

    @Test
    fun `the selection clamps when the list shrinks`() {
        var apps by mutableStateOf(listOf(app("com.a.maps", "Maps"), app("com.a.camera", "Camera")))
        compose.setContent {
            MaterialTheme {
                HiddenAppsContent(
                    state = HiddenAppsUiState(apps = apps),
                    iconLoader = { null },
                    onUnhide = {},
                    onClose = {},
                )
            }
        }

        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        compose.runOnIdle { apps = listOf(app("com.a.maps", "Maps")) }

        compose.onNodeWithText("Maps").assertIsSelected()
    }
}
