package com.crowleysimon.launcher

import android.app.Application
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.provider.Settings
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.RealAppLauncherRule
import com.crowleysimon.launcher.testing.RealHomeRoleRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.role.RealHomeRoleRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The role-request intent's wire format, hidden from the public SDK stubs. */
private const val ACTION_REQUEST_ROLE = "android.app.role.action.REQUEST_ROLE"
private const val EXTRA_ROLE_NAME = "android.intent.extra.ROLE_NAME"

/**
 * The default-home explainer and the settings row over the **real**
 * `AndroidHomeRole` and `IntentAppLauncher`.
 *
 * Every existing flow test substitutes `FakeHomeRole` + `FakeAppLauncher`, so
 * the production `RoleManager` reads and the actual system-intent launches had
 * no test at all. Here the shadow's role state drives the real binding and the
 * started activity in the activity/application shadows is the assertion target.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class DefaultHomeRealRoleFlowTest {

    @get:Rule(order = 0)
    val realLauncher = RealAppLauncherRule()

    @get:Rule(order = 1)
    val realRole = RealHomeRoleRule(held = false)

    @get:Rule(order = 2)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 3)
    val composeRule = LauncherAppRobot()

    private val home = RealHomeRoleRobot(composeRule)

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app("com.example.camera", "Camera"))
        TestDoubles.packageSource.notifyChange()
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

    private fun roleManager(): RoleManager =
        application().getSystemService(RoleManager::class.java)
    /** A resolvable handler for [intent] in the shadow package manager. */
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
    fun `OK on the explainer requests the real home role`() {
        home.awaitExplainer()

        home.dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = home.awaitStartedIntent()
        assertEquals(ACTION_REQUEST_ROLE, started.action)
        assertEquals(RoleManager.ROLE_HOME, started.getStringExtra(EXTRA_ROLE_NAME))
        // The request landed on the first chain step; the fallbacks stayed put.
        assertNull(shadowOf(application()).peekNextStartedActivity())
    }

    @Test
    fun roleRequestsAreActivityScopedAndCancellationOpensHomeSettings() {
        home.awaitExplainer()

        home.dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        val explainerRequest = home.awaitRoleRequest()
        assertEquals(ACTION_REQUEST_ROLE, explainerRequest.action)
        assertEquals(
            "the role request must not carry NEW_TASK",
            0,
            explainerRequest.flags and Intent.FLAG_ACTIVITY_NEW_TASK,
        )

        home.cancelRoleRequest(explainerRequest)
        assertEquals(Settings.ACTION_HOME_SETTINGS, home.awaitStartedIntent().action)

        // Reach the same action from the Settings row: it must use the activity
        // launch too, not the old application-context launch with NEW_TASK.
        home.dispatch(KeyEvent.KEYCODE_BACK)
        home.awaitGrid()
        home.dispatch(KeyEvent.KEYCODE_STAR)
        home.awaitDefaultHomeSettings()

        home.dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        val settingsRequest = home.awaitRoleRequest()
        assertEquals(ACTION_REQUEST_ROLE, settingsRequest.action)
        assertEquals(
            "the Settings row must use the same activity-scoped launch",
            0,
            settingsRequest.flags and Intent.FLAG_ACTIVITY_NEW_TASK,
        )

        home.cancelRoleRequest(settingsRequest)
        assertEquals(Settings.ACTION_HOME_SETTINGS, home.awaitStartedIntent().action)
    }

    @Test
    fun `a ROM without the role dialog falls back to the home settings screen`() {
        home.awaitExplainer()
        shadowOf(roleManager()).removeAvailableRole(RoleManager.ROLE_HOME)

        home.dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = home.awaitStartedIntent()
        assertEquals(Settings.ACTION_HOME_SETTINGS, started.action)
    }

    @Test
    fun `a ROM with neither the role dialog nor home settings opens the settings app`() {
        home.awaitExplainer()
        shadowOf(roleManager()).removeAvailableRole(RoleManager.ROLE_HOME)
        // The production chain treats a refused start as failure, so make
        // Robolectric enforce resolution and give only the last-resort intent a
        // handler: the third step is the one that can land.
        shadowOf(application()).checkActivities(true)
        addResolver(Intent(Settings.ACTION_SETTINGS))

        home.dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = home.awaitStartedIntent()
        assertEquals(Settings.ACTION_SETTINGS, started.action)
    }

    @Test
    fun `the Not now row leaves the explainer`() {
        home.awaitExplainer()

        home.clickNotNow()

        home.awaitGrid()
    }

    @Test
    fun `the explainer hides the hint bar when only obvious actions exist`() {
        home.awaitExplainer()

        home.assertExplainerHintsHidden()
    }

    @Test
    fun `Back at the root without the home role finishes the app`() {
        home.awaitExplainer()

        // The explainer was pushed over the grid, so the first Back dismisses it.
        home.dispatch(KeyEvent.KEYCODE_BACK)
        home.awaitGrid()

        // Now at the root and not the home app: Back behaves like any app. The
        // held-role half asserts the opposite and is mutation-proven in
        // HomeGridFlowTest; this is the branch that must close the activity.
        val finishing = home.backAtRootAndReadFinishing()
        assertTrue("Back at the root without the role must finish", finishing)
    }

    @Test
    fun `a held OK on the explainer asks for the role once`() {
        home.awaitExplainer()

        // A real hold: DOWN(0), DOWN(1..3), UP. The repeat guard must let only
        // the initial press through.
        home.holdExplainerOk(repeats = 3)

        val started = home.awaitStartedIntents()
        assertEquals("a held OK must request the role exactly once", 1, started.size)
        assertEquals(ACTION_REQUEST_ROLE, started.single().action)
    }

    @Test
    fun `the settings row asks the real role for the default home`() {
        home.awaitExplainer()
        home.dispatch(KeyEvent.KEYCODE_BACK)
        home.awaitGrid()

        home.dispatch(KeyEvent.KEYCODE_STAR)
        home.awaitDefaultHomeSettings()

        // Row 1 owns focus on entry; OK requests the role.
        home.dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = home.awaitStartedIntent()
        assertEquals(ACTION_REQUEST_ROLE, started.action)
        assertEquals(RoleManager.ROLE_HOME, started.getStringExtra(EXTRA_ROLE_NAME))
    }
}
