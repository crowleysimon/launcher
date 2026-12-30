package com.crowleysimon.launcher

import android.view.KeyEvent
import androidx.lifecycle.Lifecycle
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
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
    val launcher = HomeActivityRobot()

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(testApp(CAMERA, "Camera"))
        TestDoubles.packageSource.notifyChange()
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
            FilteredNotification("k2", CAMERA, "Bo", "Standup?", 2L),
        )
        launcher.notificationLog.awaitBadge(2)
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `a failed remove keeps the entry and the screen`() {
        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("Ada")

        TestDoubles.notificationLog.failNextWrite = true
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        // The write threw; the entry it would have removed is still there and
        // nothing escaped to the activity.
        launcher.notificationLog.awaitEntry("Ada")
        assertEquals(Lifecycle.State.RESUMED, launcher.lifecycleState)
    }

    @Test
    fun `a failed clear keeps the log and the screen`() {
        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("Ada")

        TestDoubles.notificationLog.failNextWrite = true
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.notificationLog.awaitClearConfirm()
        launcher.notificationLog.confirmClearDialog()

        launcher.notificationLog.awaitEntry("Ada")
        assertEquals(Lifecycle.State.RESUMED, launcher.lifecycleState)
    }

    private companion object {
        const val CAMERA = "com.example.camera"
    }
}
