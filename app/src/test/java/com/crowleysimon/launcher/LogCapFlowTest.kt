package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.notifications.NotificationLog
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.RealNotificationLogRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * LOG-10: the cap, newest-first ordering and update-in-place were tier 1/2.
 * This drives them through the real DataStore log and the real log screen.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class LogCapFlowTest {

    @get:Rule(order = 0)
    val logRule = RealNotificationLogRule()

    @get:Rule(order = 1)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 2)
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var log: NotificationLog

    private val pump = { launcher.waitForIdle() }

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
    fun `the real log keeps at most fifty entries and shows the newest first`() {
        onStore(pump) {
            repeat(51) { index ->
                log.record(
                    FilteredNotification(
                        key = "k$index",
                        packageName = CHAT,
                        title = "Title $index",
                        text = null,
                        postedAt = index.toLong(),
                    ),
                )
            }
        }

        // 51 records, 50 kept: the oldest fell off.
        launcher.notificationLog.awaitBadge(50)

        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("Title 50")
        launcher.notificationLog.awaitEntry("Title 49")
    }

    @Test
    fun `a repeated key updates the entry in place`() {
        onStore(pump) {
            log.record(FilteredNotification("k1", CHAT, "One", null, 1L))
            log.record(FilteredNotification("k2", CHAT, "Two", null, 2L))
            log.record(FilteredNotification("k1", CHAT, "One again", null, 3L))
        }

        // Three writes, two distinct keys.
        launcher.notificationLog.awaitBadge(2)

        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("One again")
        launcher.notificationLog.awaitEntry("Two")
        launcher.notificationLog.assertEntryAbsent("One")
    }

    private companion object {
        const val CHAT = "com.example.chat"
    }
}
