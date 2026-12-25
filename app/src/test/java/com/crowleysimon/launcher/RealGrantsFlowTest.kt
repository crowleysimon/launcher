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
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotificationListenerService
import com.crowleysimon.launcher.testing.RealAppLauncherRule
import com.crowleysimon.launcher.testing.RealHomeRoleRule
import com.crowleysimon.launcher.testing.RealNotificationAccessRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.role.RealGrantsRobot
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
    val composeRule = LauncherAppRobot()

    private val grants = RealGrantsRobot(composeRule)

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app("com.example.camera", "Camera"))
        TestDoubles.packageSource.notifyChange()
        grants.awaitGrid()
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

    private fun application() = ApplicationProvider.getApplicationContext<Application>()

    private fun listenerComponent(): ComponentName =
        ComponentName(application(), FilteredNotificationListenerService::class.java)

    private fun notificationManager(): NotificationManager =
        application().getSystemService(NotificationManager::class.java)

    private fun roleManager(): RoleManager =
        application().getSystemService(RoleManager::class.java)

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

        grants.dispatch(KeyEvent.KEYCODE_STAR)
        grants.awaitDefaultHomeSettings()
        // Rows: 0 default home, 1 hidden, 2 notification filter.
        grants.dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        grants.dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        grants.dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        grants.awaitNotificationAccess()

        // The access row is the first row and owns the initial selection.
        grants.dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = grants.awaitStartedIntent()
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, started.action)
        assertEquals(
            listenerComponent().flattenToString(),
            started.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME),
        )
    }

    @Test
    fun `the log Grant hint opens the real notification-access screen`() {
        addResolver(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS))

        grants.dispatch(KeyEvent.KEYCODE_0)
        grants.awaitText("Grant notification access", substring = true)

        grants.clickGrant()

        val started = grants.awaitStartedIntent()
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, started.action)
        assertEquals(
            listenerComponent().flattenToString(),
            started.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME),
        )
    }

    @Test
    fun `a notification-access grant made while backgrounded is re-read on resume`() {
        grants.dispatch(KeyEvent.KEYCODE_STAR)
        // The real NotificationManager read: no grant yet, so the row says so.
        grants.awaitText("Access needed")

        shadowOf(notificationManager())
            .setNotificationListenerAccessGranted(listenerComponent(), true)
        grants.resumeFromBackground()

        // Granted and nothing filtered: the same row flips to "Off", and only
        // the real on-resume refresh could have produced it.
        grants.awaitText("Off")
    }

    @Test
    fun `a home-role change made while backgrounded is re-read on resume`() {
        grants.dispatch(KeyEvent.KEYCODE_STAR)
        // The real RoleManager read: the rule held the role, so row 1 says Yes.
        grants.awaitText("Yes")

        shadowOf(roleManager()).removeHeldRole(RoleManager.ROLE_HOME)
        grants.resumeFromBackground()

        grants.awaitText("Not set")
    }
}
