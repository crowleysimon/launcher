package com.crowleysimon.launcher.ui.screens.log

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppKey
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.notifications.NotificationOpenTargets
import com.crowleysimon.launcher.notifications.PostedNotification
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.FakeNotificationLog
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.HardwareKey
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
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
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val access = FakeNotificationAccess()
    private val log = FakeNotificationLog()
    private val openTargets = NotificationOpenTargets()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: NotificationLogViewModel
    private lateinit var navigator: Navigator
    private lateinit var controller: AppController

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
        navigator = Navigator().apply { push(Screen.NotificationLog) }
        controller = AppController(navigator)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    NotificationLogScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        // The access state arrives from the fake; the log is seeded by the test.
        compose.waitUntil(TIMEOUT) { viewModel.state.value.accessGranted == access.granted.value }
        compose.waitForIdle()
    }

    @Test
    fun `a row shows the title, the body, the app and the time`() {
        access.setGranted(true)
        log.seed(notification())
        setContent()

        compose.onNodeWithText(str(R.string.title_notification_log)).assertExists()
        compose.onNodeWithText("Ada").assertExists()
        compose.onNodeWithText("Lunch?").assertExists()
        compose.onNodeWithText("Chat · 14:30").assertExists()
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

        compose.onNodeWithText("Work Chat").assertExists()
        compose.onNodeWithText("Work Chat · 14:30", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Unread message").assertExists()
    }

    @Test
    fun `an app that is not installed falls back to its package name`() {
        access.setGranted(true)
        log.seed(notification(packageName = "com.a.gone"))
        setContent()

        compose.onNodeWithText("com.a.gone · 14:30", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `an empty granted log says so and hides the hint bar`() {
        access.setGranted(true)
        setContent()

        compose.onNodeWithText(str(R.string.log_empty)).assertExists()
        compose.onNodeWithText("Close").assertDoesNotExist()
        compose.onNodeWithText("Open").assertDoesNotExist()
        compose.onNodeWithText(str(R.string.hint_clear)).assertDoesNotExist()
    }

    @Test
    fun `a missing grant is explained and the grant hint opens the settings`() {
        setContent()

        compose.onNodeWithText(str(R.string.log_access_needed)).assertExists()
        compose.onNodeWithText(str(R.string.hint_grant)).assertExists()
        compose.onNodeWithText("Open").assertDoesNotExist()

        compose.onNodeWithText(str(R.string.hint_grant)).performClick()
        compose.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(
            FakeNotificationAccess.REQUEST_ACTION,
            launcher.launched.single().action,
        )
    }

    @Test
    fun `OK on the access-needed log opens the notification access settings`() {
        setContent()

        compose.onNodeWithText(str(R.string.log_access_needed)).assertExists()

        // The access-needed state advertises OK Grant, so the screen must
        // register OK with the controller rather than rely on a touch target.
        assertEquals(true, controller.handleDpad(KeyEvent.KEYCODE_DPAD_CENTER, true))
        compose.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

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
        compose.onNodeWithText(str(R.string.log_access_needed)).assertExists()
        compose.onNodeWithText("Launcher", substring = true).assertExists()
        compose.onNodeWithText("Allow restricted settings first", substring = true).assertExists()

        compose.onNodeWithText(str(R.string.hint_grant)).performClick()
        compose.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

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

        compose.onNodeWithText("Open").assertDoesNotExist()
        compose.onNodeWithText(str(R.string.hint_clear)).assertExists()
    }

    @Test
    fun `clear asks first and only the confirm empties the log`() {
        access.setGranted(true)
        log.seed(notification())
        setContent()

        compose.onNodeWithText(str(R.string.hint_clear)).performClick()
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(str(R.string.confirm_clear_log_title))
                .fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText(str(R.string.confirm_clear_log_title)).assertExists()
        compose.onNodeWithText(str(R.string.confirm_clear_log_message)).assertExists()
        compose.onNodeWithText("Ada").assertExists()

        // "Clear" names both the hint bar and the dialog's confirm button; the
        // dialog is composed after the bar, so the last match is the confirm.
        compose.onAllNodesWithText(str(R.string.hint_clear)).assertCountEquals(2)
        compose.onAllNodesWithText(str(R.string.hint_clear)).onLast().performClick()
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(str(R.string.log_empty)).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText(str(R.string.log_empty)).assertExists()
        assertTrue(log.entries.value.isEmpty())
    }

    @Test
    fun `the star key opens the same clear confirmation`() {
        access.setGranted(true)
        log.seed(notification())
        setContent()

        assertEquals(true, controller.handleKey(HardwareKey.Star))
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(str(R.string.confirm_clear_log_title))
                .fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText(str(R.string.confirm_clear_log_title)).assertExists()
    }

    @Test
    fun `the star key is ignored on an empty log`() {
        access.setGranted(true)
        setContent()

        // Nothing to clear, so the screen must not consume the key.
        assertEquals(false, controller.handleKey(HardwareKey.Star))

        compose.onAllNodesWithText(str(R.string.confirm_clear_log_title)).assertCountEquals(0)
    }

    @Test
    fun `opening a row launches its app and drops the entry`() {
        access.setGranted(true)
        log.seed(notification())
        setContent()

        compose.onNodeWithText("Ada").performClick()
        compose.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(CHAT, launcher.launched.single().component?.packageName)
        compose.waitUntil(TIMEOUT) { log.entries.value.isEmpty() }
        compose.onNodeWithText(str(R.string.log_empty)).assertExists()
    }

    @Test
    fun `an app that will not open is reported on the log`() {
        access.setGranted(true)
        launcher.succeed = false
        log.seed(notification())
        setContent()

        compose.onNodeWithText("Ada").performClick()
        compose.waitUntil(TIMEOUT) { viewModel.state.value.launchError != null }

        compose.onNodeWithText(str(R.string.error_launch_failed, "Chat")).assertExists()
    }

    private companion object {
        const val CHAT = "com.a.chat"
        const val TIMEOUT = 5_000L
    }
}
