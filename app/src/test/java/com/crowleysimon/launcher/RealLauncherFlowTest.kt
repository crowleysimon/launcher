package com.crowleysimon.launcher

import android.app.Application
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.notifications.NotificationLog
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.RealAppLauncherRule
import com.crowleysimon.launcher.testing.RealNotificationLogRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.onStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Launch routing through the **real** `IntentAppLauncher`.
 *
 * Every existing flow test substitutes `FakeAppLauncher`, so the production
 * launch (`context.startActivity` with the flags it sets) was only exercised at
 * tier 2. Here the started activity in the application shadow is the
 * assertion target: one class covers the home grid, the dialer, All apps and
 * the log fallback, plus the two system intents (app info, uninstall).
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class RealLauncherFlowTest {

    @get:Rule(order = 0)
    val logRule = RealNotificationLogRule()

    @get:Rule(order = 1)
    val realLauncher = RealAppLauncherRule()

    @get:Rule(order = 2)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 3)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    @Inject
    lateinit var log: NotificationLog

    init {
        // The log screen only renders rows while the listener grant is held.
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app(CAMERA, "Camera"),
            app(CHAT, "Chat"),
            app(MAPS, "Maps"),
        )
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasText("1. Assign"), 5_000)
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

    private val pump = { composeRule.waitForIdle() }

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    private fun application() = ApplicationProvider.getApplicationContext<Application>()

    /** Pops the intent the production launcher started from the application. */
    private fun awaitStartedIntent(): Intent {
        composeRule.waitUntil(5_000) { shadowOf(application()).peekNextStartedActivity() != null }
        return shadowOf(application()).nextStartedActivity
    }

    private fun openAllApps() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }

    /** `#`, then `*` on the focused row: Camera, unpinned. */
    private fun openActions() {
        openAllApps()
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)
    }

    @Test
    fun `OK on a filled tile starts the real app intent`() {
        onStore(pump) { settings.assignSlot(0, CAMERA) }
        composeRule.waitUntilExactlyOneExists(hasText("1. Camera"), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = awaitStartedIntent()
        assertEquals(CAMERA, started.component?.packageName)
        // Launchers reset a resumed task; the production launcher's own flags.
        assertTrue(
            "the launched intent must start a fresh task",
            started.flags and
                (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED) != 0,
        )
    }

    @Test
    fun `digit 3 starts the real app intent for its slot`() {
        onStore(pump) { settings.assignSlot(2, MAPS) }
        composeRule.waitUntilExactlyOneExists(hasText("3. Maps"), 5_000)

        dispatch(KeyEvent.KEYCODE_3)

        val started = awaitStartedIntent()
        assertEquals(MAPS, started.component?.packageName)
    }

    @Test
    fun `Call starts the real dialer intent`() {
        dispatch(KeyEvent.KEYCODE_CALL)

        val started = awaitStartedIntent()
        assertEquals(Intent.ACTION_DIAL, started.action)
    }

    @Test
    fun `OK on a focused all-apps row starts the real app intent`() {
        openAllApps()

        // Camera sorts first and owns the initial selection.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = awaitStartedIntent()
        assertEquals(CAMERA, started.component?.packageName)
    }

    @Test
    fun `App info starts the real system details intent`() {
        openActions()

        // Row 5 is App info.
        dispatch(KeyEvent.KEYCODE_5)

        val started = awaitStartedIntent()
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.action)
        assertEquals("package:$CAMERA", started.data?.toString())
    }

    @Test
    fun `confirming the uninstall starts the real package delete intent`() {
        openActions()

        // Row 6 is Uninstall; the confirm is its own window.
        dispatch(KeyEvent.KEYCODE_6)
        composeRule.waitUntilExactlyOneExists(hasText("Uninstall?"), 5_000)
        composeRule.onNode(hasText("Uninstall") and hasAnyAncestor(isDialog())).performClick()

        val started = awaitStartedIntent()
        assertEquals(Intent.ACTION_DELETE, started.action)
        assertEquals("package:$CAMERA", started.data?.toString())
    }

    @Test
    fun `an orphan log row falls back to the real app launch`() {
        // Written straight to the real log with no remembered PendingIntent, as
        // a notification from before the process started would be.
        onStore(pump) { log.record(FilteredNotification("orphan", CHAT, "Standup?", null, 1L)) }
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (1)"), 5_000)

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Standup?"), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = awaitStartedIntent()
        assertEquals(CHAT, started.component?.packageName)
        // Opening the fallback removes the entry from the real log.
        composeRule.waitUntilExactlyOneExists(hasText("No filtered notifications"), 5_000)
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val CHAT = "com.example.chat"
        const val MAPS = "com.example.maps"
    }
}
