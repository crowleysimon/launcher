package com.crowleysimon.launcher

import android.content.Intent
import androidx.lifecycle.Lifecycle
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.storage.LogFailureContainmentFlowRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * LOG-14: a failing log write during open/clear is contained — the log survives
 * and no crash escapes.
 *
 * `FakeNotificationLog.failNextWrite` injects the failure the production
 * `runCatching` is there for; the observable is that the entry is still on
 * screen and the activity is untouched.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class LogFailureContainmentFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = LogFailureContainmentFlowRobot()

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app(CAMERA, "Camera"))
        TestDoubles.packageSource.notifyChange()
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
            FilteredNotification("k2", CAMERA, "Bo", "Standup?", 2L),
        )
        composeRule.awaitText("Filtered (2)")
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
    fun `a failed remove keeps the entry and the screen`() {
        composeRule.openLogAndFocusAda()

        TestDoubles.notificationLog.failNextWrite = true
        composeRule.failNextRemove()

        // The write threw; the entry it would have removed is still there and
        // nothing escaped to the activity.
        composeRule.awaitText("Ada")
        assertEquals(Lifecycle.State.RESUMED, composeRule.activity.lifecycle.currentState)
    }

    @Test
    fun `a failed clear keeps the log and the screen`() {
        composeRule.openLogAndFocusAda()

        TestDoubles.notificationLog.failNextWrite = true
        composeRule.requestClear()
        composeRule.confirmClear()

        composeRule.awaitText("Ada")
        assertEquals(Lifecycle.State.RESUMED, composeRule.activity.lifecycle.currentState)
    }

    private companion object {
        const val CAMERA = "com.example.camera"
    }
}
