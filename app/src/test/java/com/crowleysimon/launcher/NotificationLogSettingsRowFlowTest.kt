package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.notifications.LauncherNotificationRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Notification log row in Settings: it must show the live entry count and
 * open the log. Kept separate from SettingsFlowTest so it compiles against the
 * settings screen without the row and fails on the missing count.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class NotificationLogSettingsRowFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val launcherApp = LauncherAppRobot()

    private val notifications = LauncherNotificationRobot(launcherApp)

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.example.camera", "Camera"),
            app("com.example.launcher", "Launcher"),
        )
        TestDoubles.packageSource.notifyChange()
        notifications.awaitTag("tile-0")
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun openSettings() {
        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        notifications.awaitText("Default home", substring = true)
    }

    @Test
    fun notificationLogRowShowsLiveCountAndOpensLog() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", "com.example.camera", "Ada", "Lunch?", 1L),
            FilteredNotification("k2", "com.example.launcher", "Bo", "Standup?", 2L),
        )

        openSettings()
        notifications.awaitText("2 notifications")

        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", "com.example.camera", "Ada", "Lunch?", 1L),
            FilteredNotification("k2", "com.example.launcher", "Bo", "Standup?", 2L),
            FilteredNotification("k3", "com.example.camera", "Cy", "Coffee?", 3L),
        )
        notifications.awaitText("3 notifications")

        // Row 4 is Notification log: three Downs from the first row.
        repeat(3) { notifications.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        notifications.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        notifications.awaitText("Ada")
    }
}
