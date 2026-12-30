package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.RealNotificationLogRule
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
 * LOG-11: the log is read back from disk on the next process.
 *
 * [RealNotificationLogRule]'s `prepare` writes two entries through a first real
 * store over the file and cancels its scope before the graph's store opens; the
 * activity then reads them, so this is a store restart rather than a shared
 * in-memory instance. Tier 2 covered the same round-trip without Hilt or an
 * activity.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class LogRestartFlowTest {

    @get:Rule(order = 0)
    val logRule = RealNotificationLogRule(prepare = { log ->
        log.record(FilteredNotification("k1", CHAT, "Ada", "Lunch?", 1L))
        log.record(FilteredNotification("k2", CHAT, "Bo", "Standup?", 2L))
    })

    @get:Rule(order = 1)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 2)
    val launcher = HomeActivityRobot()

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(testApp(CHAT, "Chat"))
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `a log written before this process is read back through the activity`() {
        // Home's hint is fed by the log flow, so it proves the read before the
        // screen is even opened.
        launcher.notificationLog.awaitBadge(2)

        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("Ada")
        launcher.notificationLog.awaitEntry("Standup?")
    }

    private companion object {
        const val CHAT = "com.example.chat"
    }
}
