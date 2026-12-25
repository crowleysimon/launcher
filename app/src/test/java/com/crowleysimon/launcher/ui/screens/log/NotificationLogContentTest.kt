package com.crowleysimon.launcher.ui.screens.log

import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.notifications.NotificationLogContentRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationLogContentTest {
    @get:Rule val screen = ScreenTestHarness()

    private val log = NotificationLogContentRobot(screen)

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

    @Test
    fun `a row shows title, body, app and time`() {
        log.show(NotificationLogUiState(accessGranted = true, items = listOf(item())))

        log.assertTextExists("Ada")
        log.assertTextExists("Lunch?")
        log.assertTextExists("Chat · 14:32")
    }

    @Test
    fun `a row without text falls back to the app label as title`() {
        log.show(
            NotificationLogUiState(
                accessGranted = true,
                items = listOf(item(title = null, text = null, appLabel = "Mail")),
            ),
        )

        // Title and "Mail · 14:32" both render the label (unmerged: the row merges its texts).
        log.assertTextExists("Mail", useUnmergedTree = true)
        log.assertTextExists("Mail · 14:32", useUnmergedTree = true)
    }

    @Test
    fun `the empty state depends on the grant`() {
        log.show(NotificationLogUiState(accessGranted = true))
        log.assertTextExists("No filtered notifications")
    }

    @Test
    fun emptyCopyIsInsetFromScreenEdge() {
        log.show(NotificationLogUiState(accessGranted = true))

        log.assertCopyInset("No filtered notifications", copyName = "empty copy")
    }

    @Test
    fun accessNeededCopyIsInsetFromScreenEdge() {
        log.show(NotificationLogUiState(accessGranted = false))

        log.assertCopyInset(
            "Grant notification access to catch notifications from filtered apps",
            copyName = "access copy",
        )
        log.assertCopyInset(
            "Enable Launcher on the next screen",
            copyName = "access body",
            substring = true,
        )
    }

    @Test
    fun `without access the screen asks for the grant`() {
        var granted = false
        log.show(NotificationLogUiState(accessGranted = false), onGrant = { granted = true })

        log.assertTextExists("Grant notification access to catch notifications from filtered apps")
        log.clickText("Grant")
        log.runOnIdle { assertEquals(true, granted) }
    }

    @Test
    fun `clicking a row opens it and the clear hint reports`() {
        var opened: LogItem? = null
        var cleared = false
        log.show(
            NotificationLogUiState(accessGranted = true, items = listOf(item())),
            onOpen = { opened = it },
            onClear = { cleared = true },
        )

        log.clickText("Ada")
        log.runOnIdle { assertEquals("k", opened?.notification?.key) }

        log.clickText("Clear")
        log.runOnIdle { assertEquals(true, cleared) }
    }
}
