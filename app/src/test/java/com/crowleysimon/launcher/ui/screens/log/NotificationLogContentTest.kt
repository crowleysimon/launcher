package com.crowleysimon.launcher.ui.screens.log

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationLogContentTest {
    @get:Rule val compose = createComposeRule()

    private fun item(
        key: String = "k",
        title: String? = "Ada",
        text: String? = "Lunch?",
        appLabel: String = "Chat",
    ) = LogItem(
        notification = FilteredNotification(key, "com.a.chat", title, text, 0L),
        appLabel = appLabel,
        entry = null,
    )

    private fun setContent(
        state: NotificationLogUiState,
        onOpen: (LogItem) -> Unit = {},
        onClear: () -> Unit = {},
        onGrant: () -> Unit = {},
    ) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    NotificationLogContent(
                        state = state,
                        timestamp = { "14:32" },
                        iconLoader = { null },
                        onOpen = onOpen,
                        onClear = onClear,
                        onGrant = onGrant,
                        onClose = {},
                    )
                }
            }
        }
    }

    @Test
    fun `a row shows title, body, app and time`() {
        setContent(NotificationLogUiState(accessGranted = true, items = listOf(item())))

        compose.onNodeWithText("Ada").assertExists()
        compose.onNodeWithText("Lunch?").assertExists()
        compose.onNodeWithText("Chat · 14:32").assertExists()
    }

    @Test
    fun `a row without text falls back to the app label as title`() {
        setContent(
            NotificationLogUiState(
                accessGranted = true,
                items = listOf(item(title = null, text = null, appLabel = "Mail")),
            ),
        )

        // Title and "Mail · 14:32" both render the label (unmerged: the row merges its texts).
        compose.onNodeWithText("Mail", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Mail · 14:32", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `the empty state depends on the grant`() {
        setContent(NotificationLogUiState(accessGranted = true))
        compose.onNodeWithText("No filtered notifications").assertExists()
    }

    @Test
    fun emptyCopyIsInsetFromScreenEdge() {
        setContent(NotificationLogUiState(accessGranted = true))

        val copy = compose.onNodeWithText("No filtered notifications").getUnclippedBoundsInRoot()
        assertTrue("the empty copy started at ${copy.left}", copy.left >= 12.dp)
    }

    @Test
    fun accessNeededCopyIsInsetFromScreenEdge() {
        setContent(NotificationLogUiState(accessGranted = false))

        val title = compose
            .onNodeWithText("Grant notification access to catch notifications from filtered apps")
            .getUnclippedBoundsInRoot()
        assertTrue("the access copy started at ${title.left}", title.left >= 12.dp)

        val body = compose
            .onNodeWithText("Enable Launcher on the next screen", substring = true)
            .getUnclippedBoundsInRoot()
        assertTrue("the access body started at ${body.left}", body.left >= 12.dp)
    }

    @Test
    fun `without access the screen asks for the grant`() {
        var granted = false
        setContent(NotificationLogUiState(accessGranted = false), onGrant = { granted = true })

        compose.onNodeWithText(
            "Grant notification access to catch notifications from filtered apps",
        ).assertExists()
        compose.onNodeWithText("Grant").performClick()
        compose.runOnIdle { assertEquals(true, granted) }
    }

    @Test
    fun `clicking a row opens it and the clear hint reports`() {
        var opened: LogItem? = null
        var cleared = false
        setContent(
            NotificationLogUiState(accessGranted = true, items = listOf(item())),
            onOpen = { opened = it },
            onClear = { cleared = true },
        )

        compose.onNodeWithText("Ada").performClick()
        compose.runOnIdle { assertEquals("k", opened?.notification?.key) }

        compose.onNodeWithText("Clear").performClick()
        compose.runOnIdle { assertEquals(true, cleared) }
    }
}
