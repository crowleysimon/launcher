package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class NotificationFilterFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val access = FakeNotificationAccess(initialGranted = false).also {
        TestDoubles.notificationAccess = it
    }

    private val pump = { launcher.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(testApp("com.a.chat", "Chat"))
        TestDoubles.packageSource.notifyChange()
        launcher.waitForIdle()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `settings shows the filter value and the filter screen toggles an app`() {
        access.setGranted(true)
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.settings.awaitRow("Notification filter", substring = true)
        launcher.settings.awaitNotificationFilterSummary("Off")

        launcher.notificationFilter.openFromSettings()
        launcher.notificationFilter.awaitAccessStatus("Granted")

        launcher.press(KeyEvent.KEYCODE_DPAD_DOWN)
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.notificationFilter.awaitAppFiltered("Chat")

        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.settings.awaitNotificationFilterSummary("1 app")
    }

    @Test
    fun `typing the digits for a late app leaves it as the only result and OK toggles it`() {
        val zulu = testApp(ZULU, "Zulu")
        TestDoubles.packageSource.entries = (1..37).map { index ->
            val suffix = index.toString().padStart(2, '0')
            testApp("com.fake.app$suffix", "App $suffix")
        } + zulu
        TestDoubles.packageSource.notifyChange()
        launcher.waitForIdle()

        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.notificationFilter.openFromSettings()
        launcher.notificationFilter.awaitApp("App 01")

        // "Zulu" is 9858 on T9 and sorts after all 37 App NN rows.
        launcher.typeDigits("9858")

        launcher.notificationFilter.awaitQuery("9858")
        launcher.notificationFilter.assertSingleApp("Zulu")
        launcher.notificationFilter.assertAppAbsent("App 01")
        launcher.notificationFilter.assertNoAllowedRows()
        launcher.notificationFilter.awaitResultCount(1)
        // The access row stays above the search results, not filtered away.
        launcher.notificationFilter.assertOpen()

        // The late app is now the focused result, so OK toggles it.
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.notificationFilter.awaitAppFiltered("Zulu")
        assertEquals(
            setOf(ZULU),
            onStore(pump) { settings.filtered.first() },
        )
    }

    @Test
    fun `without access the settings row says so and the filter screen offers the grant`() {
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.settings.awaitNotificationFilterSummary("Access needed")

        launcher.notificationFilter.openFromSettings()
        launcher.notificationFilter.awaitAccessStatus("Needed")
    }

    @Test
    fun `the access row opens the system grant screen`() {
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.notificationFilter.openFromSettings()
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)

        launcher.awaitAppLaunch()
        assertEquals(
            FakeNotificationAccess.REQUEST_ACTION,
            TestDoubles.appLauncher.launched.first().action,
        )
    }

    @Test
    fun `granting access flips the settings value`() {
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.settings.awaitNotificationFilterSummary("Access needed")

        access.setGranted(true)
        launcher.settings.awaitNotificationFilterSummary("Off")
    }

    @Test
    fun `0 opens the log and the hint is absent when empty`() {
        access.setGranted(true)
        launcher.notificationLog.assertBadgeAbsent(0)

        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitNoFilteredNotifications()
    }

    @Test
    fun `the hint shows a seeded count and opens the log`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        launcher.notificationLog.awaitBadge(1)

        launcher.notificationLog.clickBadge(1)
        launcher.notificationLog.awaitEntry("Ada")
    }

    @Test
    fun `starOnAnEmptyLogDoesNothingAndOnANonEmptyLogAsks`() {
        access.setGranted(true)
        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitNoFilteredNotifications()

        launcher.press(KeyEvent.KEYCODE_STAR)

        launcher.notificationLog.assertClearConfirmAbsent()

        // Positive control: the same key on a NON-empty log DOES open the
        // confirm, so the absence above is "nothing to clear" rather than a dead
        // `*` handler. (The sibling `star clears the log after the confirm`
        // covers the full clear; this only needs the dialog to appear.)
        TestDoubles.notificationLog.seed(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        launcher.notificationLog.awaitEntry("Ada")

        launcher.press(KeyEvent.KEYCODE_STAR)

        launcher.notificationLog.awaitClearConfirm()
    }

    @Test
    fun `star clears the log after the confirm`() {
        access.setGranted(true)
        TestDoubles.notificationLog.seed(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        launcher.notificationLog.awaitBadge(1)
        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("Ada")

        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.notificationLog.awaitClearConfirm()

        // Cancel dismisses without clearing. The dialog is its own window, so
        // activity.dispatchKeyEvent cannot reach it in Robolectric; click it.
        launcher.notificationLog.clickCancel()
        launcher.notificationLog.awaitClearConfirmGone()
        launcher.notificationLog.awaitEntry("Ada")

        // Re-open and confirm with the destructive button (the HintBar also says Clear).
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.notificationLog.awaitClearConfirm()
        launcher.notificationLog.confirmClearDialog()

        launcher.notificationLog.awaitNoFilteredNotifications()
        launcher.notificationLog.assertEntryAbsent("Ada")
    }

    private companion object {
        const val ZULU = "com.fake.zulu"
    }
}
