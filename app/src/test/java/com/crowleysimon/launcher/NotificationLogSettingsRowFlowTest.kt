package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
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
    val launcher = HomeActivityRobot()

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp("com.example.camera", "Camera"),
            testApp("com.example.launcher", "Launcher"),
        )
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun notificationLogRowShowsLiveCountAndOpensLog() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", "com.example.camera", "Ada", "Lunch?", 1L),
            FilteredNotification("k2", "com.example.launcher", "Bo", "Standup?", 2L),
        )

        launcher.settings.openToDefaultHome()
        launcher.settings.awaitNotificationLogSummary(2)

        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", "com.example.camera", "Ada", "Lunch?", 1L),
            FilteredNotification("k2", "com.example.launcher", "Bo", "Standup?", 2L),
            FilteredNotification("k3", "com.example.camera", "Cy", "Coffee?", 3L),
        )
        launcher.settings.awaitNotificationLogSummary(3)

        // Row 4 is Notification log: three Downs from the first row.
        repeat(3) { launcher.press(KeyEvent.KEYCODE_DPAD_DOWN) }
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.notificationLog.awaitEntry("Ada")
    }
}
