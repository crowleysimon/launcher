package com.crowleysimon.launcher

import android.app.Application
import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.notifications.FilteredNotificationListenerService
import com.crowleysimon.launcher.notifications.NotificationLog
import com.crowleysimon.launcher.notifications.NotificationOpenTargets
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.RealNotificationLogRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.onStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

/**
 * Layer 5: the filtered-notification *service*, on the real graph.
 *
 * The service is the one component the user never touches directly, and until now
 * nothing above [com.crowleysimon.launcher.notifications.FilteredNotificationHandler]
 * was exercised end to end: the handler's own suite drives it with a hand-built
 * list, and the screen tests drive the log with a hand-seeded one. The two halves
 * only the service owns — deciding from a real `StatusBarNotification`, and
 * sweeping the notifications that are *already* on screen when a package becomes
 * filtered — had no coverage at all.
 *
 * Robolectric binds a `NotificationListenerService` far enough for this:
 * `buildService` runs the real `onCreate` (so Hilt injects the real settings store
 * and the real `DataStoreNotificationLog`), `ShadowNotificationListenerService`
 * posts a real `StatusBarNotification`, and `onListenerConnected` /
 * `onNotificationPosted` are the production entry points the system itself calls.
 *
 * What is *not* observable here is the `cancelNotification` call: the shadow
 * accepts it and discards it, so there is no record to assert against. Every test
 * below therefore pins the decisions and the writes that surround it.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class NotificationServiceFlowTest {

    init {
        // Read when the graph builds the binding, which is when the compose rule
        // launches the activity — before `@Before`. The log screen only renders
        // rows at all when the listener grant is held.
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @get:Rule(order = 0)
    val logRule = RealNotificationLogRule()

    @get:Rule(order = 1)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    @Inject
    lateinit var log: NotificationLog

    @Inject
    lateinit var openTargets: NotificationOpenTargets

    private var controller: ServiceController<*>? = null

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app(CHAT, "Chat"))
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
    }

    @After
    fun tearDown() {
        controller?.destroy()
        controller = null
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

    /** The real service, created the way the system creates it. */
    private fun service(): FilteredNotificationListenerService =
        serviceController().get() as FilteredNotificationListenerService

    private fun serviceController(): ServiceController<*> {
        val existing = controller
        if (existing != null) return existing
        return Robolectric
            .buildService(FilteredNotificationListenerService::class.java)
            .create()
            .also { controller = it }
    }

    /** A real posted notification, owned by the service's own shadow. */
    private fun post(
        packageName: String,
        title: String = "Lunch?",
        text: String? = "with Bo",
        probeAction: String = PROBE_ACTION,
    ): String {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val notification = Notification().apply {
            extras.putCharSequence(Notification.EXTRA_TITLE, title)
            if (text != null) extras.putCharSequence(Notification.EXTRA_TEXT, text)
            contentIntent = PendingIntent.getActivity(
                context,
                probeAction.hashCode() + title.hashCode(),
                Intent(probeAction, Uri.parse("launcher-probe://$title")),
                PendingIntent.FLAG_IMMUTABLE,
            )
        }
        shadowOf(service()).addActiveNotification(packageName, notification.hashCode(), notification)
        return keyOf(packageName)
    }

    private fun keyOf(packageName: String): String =
        service().activeNotifications.orEmpty().last { it.packageName == packageName }.key

    private fun entries() = onStore(pump) { log.entries.first() }

    @Test
    fun `a filtered post reaches the real log and is remembered for reopening`() {
        onStore(pump) { settings.filter(CHAT) }

        val key = post(CHAT)
        service().onNotificationPosted(service().activeNotifications.first { it.key == key })

        composeRule.waitUntil(LOG_WAIT) { entries().isNotEmpty() }
        val recorded = entries().single()
        assertEquals(key, recorded.key)
        assertEquals(CHAT, recorded.packageName)
        assertEquals("Lunch?", recorded.title)
        assertEquals("with Bo", recorded.text)
        // A PendingIntent cannot be persisted, so it is held in memory only: the
        // log row will reopen the notification itself rather than the app.
        composeRule.waitUntil(LOG_WAIT) { openTargets.get(key) != null }
    }

    @Test
    fun `an unfiltered app's notification is left completely alone`() {
        val key = post(CHAT)

        service().onNotificationPosted(service().activeNotifications.first { it.key == key })
        // The connect sweep is the other path into the same decision.
        service().onListenerConnected()
        idle()

        assertTrue("an unfiltered post must not be logged", entries().isEmpty())
        assertNull("an unfiltered post must not be remembered", openTargets.get(key))

        // Positive control: the same post IS logged once the app is filtered,
        // so the absence above is the filter decision, not a dead service.
        onStore(pump) { settings.filter(CHAT) }
        val filteredKey = post(CHAT, title = "Standup?")
        service().onNotificationPosted(service().activeNotifications.first { it.key == filteredKey })

        composeRule.waitUntil(LOG_WAIT) { entries().any { it.key == filteredKey } }
    }

    @Test
    fun `the launcher's own notifications are never filtered`() {
        // Even with our own package on the list: filtering ourselves would make the
        // launcher swallow its own UI.
        onStore(pump) {
            settings.filter(CHAT)
            settings.filter(ownPackage())
        }

        val key = post(ownPackage(), title = "Slot saved")
        service().onNotificationPosted(service().activeNotifications.first { it.key == key })
        service().onListenerConnected()
        idle()

        assertTrue(entries().isEmpty())
        assertNull(openTargets.get(key))
    }

    @Test
    fun `connecting sweeps the notifications already on screen for a newly filtered app`() {
        // The notification goes up while Chat is still allowed, so nothing happens:
        // filtering is a decision about posts, not a retroactive one.
        val key = post(CHAT)
        service().onListenerConnected()
        idle()
        assertTrue("an allowed notification must survive the first connect", entries().isEmpty())

        onStore(pump) { settings.filter(CHAT) }

        // Now the user filters Chat and the service (re-)connects.
        service().onListenerConnected()

        composeRule.waitUntil(LOG_WAIT) { entries().any { it.key == key } }
        assertEquals("Lunch?", entries().first { it.key == key }.title)
    }

    @Test
    fun `a logged post renders its title, text, app label and timestamp`() {
        onStore(pump) { settings.filter(CHAT) }

        val key = post(CHAT)
        service().onNotificationPosted(service().activeNotifications.first { it.key == key })
        composeRule.waitUntil(LOG_WAIT) { entries().isNotEmpty() }

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Lunch?"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("with Bo"), 5_000)
        // The metadata line is "<app label> · <formatted time>"; only the time
        // is wall-clock dependent, so the label prefix is the assertion.
        composeRule.onNodeWithText("Chat · ", substring = true).assertExists()
    }

    @Test
    fun `filtering an app while the service is connected sweeps its showing notification`() {
        // The collector path: the service is connected and collecting the filter
        // set; changing it (no reconnect) must sweep what is already showing.
        service()
        val key = post(CHAT)
        service().onListenerConnected()
        idle()
        assertTrue("an allowed notification must not be logged on connect", entries().isEmpty())

        onStore(pump) { settings.filter(CHAT) }

        composeRule.waitUntil(LOG_WAIT) { entries().any { it.key == key } }
    }

    @Test
    fun `the log row reopens the notification's own intent and does not launch the app`() {
        onStore(pump) { settings.filter(CHAT) }
        val key = post(CHAT)
        service().onNotificationPosted(service().activeNotifications.first { it.key == key })
        composeRule.waitUntil(LOG_WAIT) { entries().isNotEmpty() }

        // 0 opens the log; OK opens the row the service wrote.
        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Lunch?"), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = nextAppStartedIntent()
        assertEquals(PROBE_ACTION, started?.action)
        assertEquals("launcher-probe://Lunch?", started?.data?.toString())
        assertTrue(
            "the notification's own intent replaces the app launch",
            TestDoubles.appLauncher.launched.isEmpty(),
        )
        // Opening consumes the entry and forgets the remembered intent.
        composeRule.waitUntil(LOG_WAIT) { entries().isEmpty() }
        composeRule.waitUntil(LOG_WAIT) { openTargets.get(key) == null }
    }

    @Test
    fun `confirming clear empties the real log`() {
        onStore(pump) {
            log.record(FilteredNotification("k1", CHAT, "Ada", "Lunch?", 1L))
            log.record(FilteredNotification("k2", CHAT, "Bo", "Standup?", 2L))
        }
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (2)"), 5_000)

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Clear notifications?"), 5_000)

        // The confirm dialog is its own window; DialogKeysFlowTest drives its
        // keys, this proves the clear reaches the real DataStore.
        composeRule.onNode(hasText("Clear") and hasAnyAncestor(isDialog())).performClick()

        composeRule.waitUntilExactlyOneExists(hasText("No filtered notifications"), 5_000)
        composeRule.waitUntil(LOG_WAIT) { entries().isEmpty() }
    }

    @Test
    fun `a row the service never saw falls back to launching the app`() {
        // A notification from before the process started has no remembered
        // PendingIntent, so the row must still be openable.
        onStore(pump) {
            log.record(FilteredNotification("orphan", CHAT, "Standup?", null, 1L))
        }
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (1)"), 5_000)

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Standup?"), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(CHAT, TestDoubles.appLauncher.launched.single().component?.packageName)
    }

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    private fun idle() {
        repeat(4) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()
        }
    }

    private fun ownPackage(): String =
        ApplicationProvider.getApplicationContext<android.content.Context>().packageName

    private fun nextAppStartedIntent(): Intent? =
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity

    private companion object {
        /**
         * The service writes the log on `applicationScope`, which is a real
         * background dispatcher, and the read has to leave the main looper
         * turning. Generous, because a busy build machine must not turn a slow
         * write into a red test.
         */
        const val LOG_WAIT = 20_000L

        const val CHAT = "com.example.chat"
        const val PROBE_ACTION = "com.crowleysimon.launcher.test.PROBE"
    }
}
