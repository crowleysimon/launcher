package com.crowleysimon.launcher.ui.screens.log

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppKey
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.notifications.NotificationOpenTargets
import com.crowleysimon.launcher.notifications.PostedNotification
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.FakeNotificationLog
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.notifications.NotificationLogScreenRobot
import com.crowleysimon.launcher.testing.testSettingsStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The real [NotificationLogScreen]. The content composable is covered elsewhere;
 * this covers the grant route, the clear confirm the screen owns, and the
 * star-key shortcut the screen registers with the controller.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h960dp")
class NotificationLogScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val screen = ScreenTestHarness()

    private val logScreen = NotificationLogScreenRobot(screen)
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val access = FakeNotificationAccess()
    private val log = FakeNotificationLog()
    private val openTargets = NotificationOpenTargets()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: NotificationLogViewModel

    @Before
    fun setUp() {
        settings = testSettingsStore(context, scope)
        source.entries = listOf(app(CHAT, "Chat"))
        viewModel = NotificationLogViewModel(
            log = log,
            repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            openTargets = openTargets,
            access = access,
            launcher = launcher,
            iconLoader = FakeIconLoader(),
            clock = Clock.fixed(Instant.parse("2026-09-22T14:32:00Z"), ZoneOffset.UTC),
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun app(
        packageName: String,
        label: String,
        profile: Long? = null,
    ) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        key = AppKey(profile, packageName, "$packageName.Main"),
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun notification(
        key: String = "k1",
        packageName: String = CHAT,
        title: String? = "Ada",
        text: String? = "Lunch?",
    ) = FilteredNotification(
        key = key,
        packageName = packageName,
        title = title,
        text = text,
        postedAt = Instant.parse("2026-09-22T14:30:00Z").toEpochMilli(),
    )

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun setContent() {
        logScreen.show(viewModel, access.granted.value)
    }

    @Test
    fun `a row shows the title, the body, the app and the time`() {
        access.setGranted(true)
        log.seed(notification())
        setContent()

        logScreen.assertTextExists(str(R.string.title_notification_log))
        logScreen.assertTextExists("Ada")
        logScreen.assertTextExists("Lunch?")
        logScreen.assertTextExists("Chat · 14:30")
    }

    @Test
    fun `a titleless notification shows its installed profile label`() {
        source.entries = listOf(app(CHAT, "Work Chat", profile = 10))
        source.notifyChange()
        access.setGranted(true)
        log.seed(notification(
            title = PostedNotification.from(
                key = "k1",
                packageName = CHAT,
                notification = android.app.Notification(),
                postedAt = 0L,
                isClearable = true,
            ).toLogEntry().title,
            text = "Unread message",
        ))
        setContent()

        logScreen.assertTextExists("Work Chat")
        logScreen.assertTextExists("Work Chat · 14:30", useUnmergedTree = true)
        logScreen.assertTextExists("Unread message")
    }

    @Test
    fun `an app that is not installed falls back to its package name`() {
        access.setGranted(true)
        log.seed(notification(packageName = "com.a.gone"))
        setContent()

        logScreen.assertTextExists("com.a.gone · 14:30", useUnmergedTree = true)
    }

    @Test
    fun `an empty granted log says so and hides the hint bar`() {
        access.setGranted(true)
        setContent()

        logScreen.assertTextExists(str(R.string.log_empty))
        logScreen.assertTextAbsent("Close")
        logScreen.assertTextAbsent("Open")
        logScreen.assertTextAbsent(str(R.string.hint_clear))
    }

    @Test
    fun `a missing grant is explained and the grant hint opens the settings`() {
        setContent()

        logScreen.assertTextExists(str(R.string.log_access_needed))
        logScreen.assertTextExists(str(R.string.hint_grant))
        logScreen.assertTextAbsent("Open")

        logScreen.clickText(str(R.string.hint_grant))
        logScreen.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(
            FakeNotificationAccess.REQUEST_ACTION,
            launcher.launched.single().action,
        )
    }

    @Test
    fun `OK on the access-needed log opens the notification access settings`() {
        setContent()

        logScreen.assertTextExists(str(R.string.log_access_needed))

        // The access-needed state advertises OK Grant, so the screen must
        // register OK with the controller rather than rely on a touch target.
        assertEquals(true, logScreen.pressCenter())
        logScreen.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(
            FakeNotificationAccess.REQUEST_ACTION,
            launcher.launched.single().action,
        )
    }

    @Test
    fun `a missing grant carries the restricted-settings route and OK still grants`() {
        setContent()

        // The same grant the filter screen explains, repeated where the run
        // lands: name the app to enable and the restricted-settings remedy.
        logScreen.assertTextExists(str(R.string.log_access_needed))
        logScreen.assertTextExists("Launcher", substring = true)
        logScreen.assertTextExists("Allow restricted settings first", substring = true)

        logScreen.clickText(str(R.string.hint_grant))
        logScreen.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(
            FakeNotificationAccess.REQUEST_ACTION,
            launcher.launched.single().action,
        )
    }

    @Test
    fun `a populated log adds clear to the hint bar`() {
        access.setGranted(true)
        log.seed(notification())
        setContent()

        logScreen.assertTextAbsent("Open")
        logScreen.assertTextExists(str(R.string.hint_clear))
    }

    @Test
    fun `clear asks first and only the confirm empties the log`() {
        access.setGranted(true)
        log.seed(notification())
        setContent()

        logScreen.clickText(str(R.string.hint_clear))
        logScreen.awaitAnyText(str(R.string.confirm_clear_log_title))

        logScreen.assertTextExists(str(R.string.confirm_clear_log_title))
        logScreen.assertTextExists(str(R.string.confirm_clear_log_message))
        logScreen.assertTextExists("Ada")

        // "Clear" names both the hint bar and the dialog's confirm button; the
        // dialog is composed after the bar, so the last match is the confirm.
        logScreen.assertTextCount(str(R.string.hint_clear), expected = 2)
        logScreen.clickLastText(str(R.string.hint_clear))
        logScreen.awaitAnyText(str(R.string.log_empty))

        logScreen.assertTextExists(str(R.string.log_empty))
        assertTrue(log.entries.value.isEmpty())
    }

    @Test
    fun `the star key opens the same clear confirmation`() {
        access.setGranted(true)
        log.seed(notification())
        setContent()

        assertEquals(true, logScreen.pressStar())
        logScreen.awaitAnyText(str(R.string.confirm_clear_log_title))

        logScreen.assertTextExists(str(R.string.confirm_clear_log_title))
    }

    @Test
    fun `the star key is ignored on an empty log`() {
        access.setGranted(true)
        setContent()

        // Nothing to clear, so the screen must not consume the key.
        assertEquals(false, logScreen.pressStar())

        logScreen.assertTextCount(str(R.string.confirm_clear_log_title), expected = 0)
    }

    @Test
    fun `opening a row launches its app and drops the entry`() {
        access.setGranted(true)
        log.seed(notification())
        setContent()

        logScreen.clickText("Ada")
        logScreen.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(CHAT, launcher.launched.single().component?.packageName)
        logScreen.waitUntil(TIMEOUT) { log.entries.value.isEmpty() }
        logScreen.assertTextExists(str(R.string.log_empty))
    }

    @Test
    fun `an app that will not open is reported on the log`() {
        access.setGranted(true)
        launcher.succeed = false
        log.seed(notification())
        setContent()

        logScreen.clickText("Ada")
        logScreen.waitUntil(TIMEOUT) { viewModel.state.value.launchError != null }

        logScreen.assertTextExists(str(R.string.error_launch_failed, "Chat"))
    }

    private companion object {
        const val CHAT = "com.a.chat"
        const val TIMEOUT = 5_000L
    }
}
