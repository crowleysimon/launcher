package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.RealNotificationLogRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.storage.LogCapFlowRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import com.crowleysimon.launcher.notifications.NotificationLog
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
    val composeRule = LogCapFlowRobot()

    @Inject
    lateinit var log: NotificationLog

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app(CHAT, "Chat"))
        TestDoubles.packageSource.notifyChange()
        composeRule.awaitTag("tile-0")
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.main"),
    )

    private val pump = { composeRule.waitForIdle() }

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
        composeRule.awaitText("Filtered (50)")

        composeRule.press(KeyEvent.KEYCODE_0)
        composeRule.awaitText("Title 50")
        composeRule.awaitText("Title 49")
    }

    @Test
    fun `a repeated key updates the entry in place`() {
        onStore(pump) {
            log.record(FilteredNotification("k1", CHAT, "One", null, 1L))
            log.record(FilteredNotification("k2", CHAT, "Two", null, 2L))
            log.record(FilteredNotification("k1", CHAT, "One again", null, 3L))
        }

        // Three writes, two distinct keys.
        composeRule.awaitText("Filtered (2)")

        composeRule.press(KeyEvent.KEYCODE_0)
        composeRule.awaitText("One again")
        composeRule.awaitText("Two")
        composeRule.assertTextAbsent("One")
    }

    private companion object {
        const val CHAT = "com.example.chat"
    }
}
