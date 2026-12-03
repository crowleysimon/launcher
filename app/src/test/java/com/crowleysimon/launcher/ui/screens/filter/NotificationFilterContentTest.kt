package com.crowleysimon.launcher.ui.screens.filter

import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationFilterContentTest {
    @get:Rule val compose = createComposeRule()

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun setContent(
        state: NotificationFilterUiState,
        onToggle: (String) -> Unit = {},
        onGrant: () -> Unit = {},
    ) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    NotificationFilterContent(
                        state = state,
                        iconLoader = { null },
                        onToggle = onToggle,
                        onGrant = onGrant,
                        onClose = {},
                    )
                }
            }
        }
    }

    @Test
    fun `the access row explains the grant when missing`() {
        setContent(NotificationFilterUiState(accessGranted = false))

        compose.onNodeWithText("Notification access").assertExists()
        compose.onNodeWithText("Needed").assertExists()
    }

    @Test
    fun `granted access hides the restricted-settings body`() {
        setContent(NotificationFilterUiState(accessGranted = true))

        compose.onNodeWithText("Granted").assertExists()
        compose.onNodeWithText("Grant").assertDoesNotExist()
    }

    @Test
    fun `apps show their filter state and toggle on click`() {
        var toggled: String? = null
        setContent(
            state = NotificationFilterUiState(
                apps = listOf(
                    FilterApp(app("com.a.chat", "Chat"), filtered = true),
                    FilterApp(app("com.a.mail", "Mail"), filtered = false),
                ),
            ),
            onToggle = { toggled = it },
        )

        compose.onNodeWithText("Chat").assertExists()
        compose.onNodeWithText("Filtered").assertExists()
        compose.onNodeWithText("Allowed").assertDoesNotExist()
        compose.onNodeWithText("1 filtered", substring = true).assertExists()

        compose.onNodeWithText("Mail").performClick()
        compose.runOnIdle { assertEquals("com.a.mail", toggled) }
    }
}
