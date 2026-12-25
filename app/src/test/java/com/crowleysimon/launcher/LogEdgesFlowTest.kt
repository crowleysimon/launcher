package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.storage.LogEdgesFlowRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The log's open-failure path and its timestamp rendering, both through the
 * real activity: LOG-07 had only tier 2/3 and LOG-12's screen wiring was tier 3.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class LogEdgesFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = LogEdgesFlowRobot()

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app(CAMERA, "Camera"))
        TestDoubles.packageSource.notifyChange()
        composeRule.awaitText("1. Assign")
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

    @Test
    fun `opening an uninstalled app's row reports the failure and keeps the entry`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", "com.a.ghost", "Ada", "Lunch?", 1L),
        )
        composeRule.awaitText("Filtered (1)")

        composeRule.openLog()
        composeRule.awaitText("Ada")
        composeRule.press(KeyEvent.KEYCODE_DPAD_CENTER)

        // The row has neither a remembered PendingIntent nor an installed app,
        // so it reports and stays.
        composeRule.awaitText("Couldn't open com.a.ghost")
        composeRule.awaitText("Ada")
    }

    @Test
    fun `timestamps render a time today and a day for older entries`() {
        val now = System.currentTimeMillis()
        TestDoubles.notificationLog.seed(
            FilteredNotification("now", CAMERA, "Now", null, now),
            FilteredNotification("old", CAMERA, "Old", null, now - Duration.ofDays(90).toMillis()),
        )
        composeRule.awaitText("Filtered (2)")

        composeRule.openLog()
        composeRule.awaitText("Now")

        val today = composeRule.metadataOf("Now", "Camera")
        val older = composeRule.metadataOf("Old", "Camera")
        assertTrue(
            "today's entry must render a clock time, was '$today'",
            Regex("""\d{1,2}:\d{2}""").containsMatchIn(today),
        )
        assertTrue(
            "an older entry must render a day, was '$older'",
            Regex("""\d{1,2} \p{L}{3,}""").containsMatchIn(older),
        )
    }

    private companion object {
        const val CAMERA = "com.example.camera"
    }
}
