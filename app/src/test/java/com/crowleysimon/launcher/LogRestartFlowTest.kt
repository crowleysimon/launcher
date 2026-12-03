package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.RealNotificationLogRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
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
    val composeRule = createAndroidComposeRule<MainActivity>()

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app(CHAT, "Chat"))
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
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

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    @Test
    fun `a log written before this process is read back through the activity`() {
        // Home's hint is fed by the log flow, so it proves the read before the
        // screen is even opened.
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (2)"), 5_000)

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Standup?"), 5_000)
    }

    private companion object {
        const val CHAT = "com.example.chat"
    }
}
