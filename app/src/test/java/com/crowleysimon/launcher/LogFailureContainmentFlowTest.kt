package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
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
    val composeRule = createAndroidComposeRule<MainActivity>()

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
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (2)"), 5_000)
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

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    private fun openLogAndFocusAda() {
        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)
    }

    @Test
    fun `a failed remove keeps the entry and the screen`() {
        openLogAndFocusAda()

        TestDoubles.notificationLog.failNextWrite = true
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        // The write threw; the entry it would have removed is still there and
        // nothing escaped to the activity.
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)
        assertEquals(Lifecycle.State.RESUMED, composeRule.activity.lifecycle.currentState)
    }

    @Test
    fun `a failed clear keeps the log and the screen`() {
        openLogAndFocusAda()

        TestDoubles.notificationLog.failNextWrite = true
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Clear notifications?"), 5_000)
        composeRule.onNode(hasText("Clear") and hasAnyAncestor(isDialog())).performClick()

        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)
        assertEquals(Lifecycle.State.RESUMED, composeRule.activity.lifecycle.currentState)
    }

    private companion object {
        const val CAMERA = "com.example.camera"
    }
}
