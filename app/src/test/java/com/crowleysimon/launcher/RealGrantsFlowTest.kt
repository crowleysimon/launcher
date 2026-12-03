package com.crowleysimon.launcher

import android.app.Application
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotificationListenerService
import com.crowleysimon.launcher.testing.RealAppLauncherRule
import com.crowleysimon.launcher.testing.RealHomeRoleRule
import com.crowleysimon.launcher.testing.RealNotificationAccessRule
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The live system grants over the **real** `AndroidNotificationAccess` and
 * `AndroidHomeRole` (plus the real launcher for the access screen request).
 *
 * Every existing flow test substitutes the grant seams, so the production
 * `NotificationManager.isNotificationListenerAccessGranted` /
 * `RoleManager.isRoleHeld` reads and their on-resume refresh had no test at
 * all. The shadow is flipped mid-test and the launcher activity is resumed:
 * the state that changes on screen can only have come from the real read.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class RealGrantsFlowTest {

    @get:Rule(order = 0)
    val realLauncher = RealAppLauncherRule()

    @get:Rule(order = 1)
    val realRole = RealHomeRoleRule(held = true)

    @get:Rule(order = 2)
    val realAccess = RealNotificationAccessRule()

    @get:Rule(order = 3)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 4)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app("com.example.camera", "Camera"))
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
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

    private fun application() = ApplicationProvider.getApplicationContext<Application>()

    private fun listenerComponent(): ComponentName =
        ComponentName(application(), FilteredNotificationListenerService::class.java)

    private fun notificationManager(): NotificationManager =
        application().getSystemService(NotificationManager::class.java)

    private fun roleManager(): RoleManager =
        application().getSystemService(RoleManager::class.java)

    /** Moves the real activity through a background/resume cycle. */
    private fun resume() {
        composeRule.runOnUiThread {
            composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        }
        composeRule.waitForIdle()
    }

    private fun awaitStartedIntent(): Intent {
        composeRule.waitUntil(5_000) { shadowOf(application()).peekNextStartedActivity() != null }
        return shadowOf(application()).nextStartedActivity
    }

    private fun addResolver(intent: Intent) {
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.android.settings"
                name = "Settings"
            }
        }
        shadowOf(application().packageManager).addResolveInfoForIntent(intent, info)
    }

    @Test
    fun `the access row asks for the real notification-access screen`() {
        // The production binding picks the detail settings screen when the ROM
        // has one; register it so the first branch is the one under test.
        addResolver(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS))

        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)
        // Rows: 0 default home, 1 hidden, 2 notification filter.
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Notification access"), 5_000)

        // The access row is the first row and owns the initial selection.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = awaitStartedIntent()
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, started.action)
        assertEquals(
            listenerComponent().flattenToString(),
            started.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME),
        )
    }

    @Test
    fun `the log Grant hint opens the real notification-access screen`() {
        addResolver(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS))

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(
            hasText("Grant notification access", substring = true),
            5_000,
        )

        composeRule.onNodeWithText("Grant").performClick()

        val started = awaitStartedIntent()
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, started.action)
        assertEquals(
            listenerComponent().flattenToString(),
            started.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME),
        )
    }

    @Test
    fun `a notification-access grant made while backgrounded is re-read on resume`() {
        dispatch(KeyEvent.KEYCODE_STAR)
        // The real NotificationManager read: no grant yet, so the row says so.
        composeRule.waitUntilExactlyOneExists(hasText("Access needed"), 5_000)

        shadowOf(notificationManager())
            .setNotificationListenerAccessGranted(listenerComponent(), true)
        resume()

        // Granted and nothing filtered: the same row flips to "Off", and only
        // the real on-resume refresh could have produced it.
        composeRule.waitUntilExactlyOneExists(hasText("Off"), 5_000)
    }

    @Test
    fun `a home-role change made while backgrounded is re-read on resume`() {
        dispatch(KeyEvent.KEYCODE_STAR)
        // The real RoleManager read: the rule held the role, so row 1 says Yes.
        composeRule.waitUntilExactlyOneExists(hasText("Yes"), 5_000)

        shadowOf(roleManager()).removeHeldRole(RoleManager.ROLE_HOME)
        resume()

        composeRule.waitUntilExactlyOneExists(hasText("Not set"), 5_000)
    }
}
