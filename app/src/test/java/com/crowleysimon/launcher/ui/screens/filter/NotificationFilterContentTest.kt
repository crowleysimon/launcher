package com.crowleysimon.launcher.ui.screens.filter

import android.content.Intent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.notifications.NotificationFilterContentRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationFilterContentTest {
    @get:Rule val screen = ScreenTestHarness()

    private val filter = NotificationFilterContentRobot(screen)

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    @Test
    fun `the access row explains the grant when missing`() {
        filter.show(NotificationFilterUiState(accessGranted = false))

        filter.assertTextExists("Notification access")
        filter.assertTextExists("Needed")
    }

    @Test
    fun `granted access hides the restricted-settings body`() {
        filter.show(NotificationFilterUiState(accessGranted = true))

        filter.assertTextExists("Granted")
        filter.assertTextAbsent("Grant")
    }

    @Test
    fun `apps show their filter state and toggle on click`() {
        var toggled: String? = null
        filter.show(
            state = NotificationFilterUiState(
                apps = listOf(
                    FilterApp(app("com.a.chat", "Chat"), filtered = true),
                    FilterApp(app("com.a.mail", "Mail"), filtered = false),
                ),
            ),
            onToggle = { toggled = it },
        )

        filter.assertTextExists("Chat")
        filter.assertTextExists("Filtered")
        filter.assertTextAbsent("Allowed")
        filter.assertTextExists("1 filtered", substring = true)

        filter.clickText("Mail")
        filter.runOnIdle { assertEquals("com.a.mail", toggled) }
    }
}
