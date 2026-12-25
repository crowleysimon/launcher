package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.notifications.LauncherNotificationRobot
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
    val launcherApp = LauncherAppRobot()

    private val notifications = LauncherNotificationRobot(launcherApp)

    @Inject
    lateinit var settings: SettingsStore

    private val access = FakeNotificationAccess(initialGranted = false).also {
        TestDoubles.notificationAccess = it
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app("com.a.chat", "Chat"))
        TestDoubles.packageSource.notifyChange()
        notifications.waitForIdle()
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

    @Test
    fun `settings shows the filter value and the filter screen toggles an app`() {
        access.setGranted(true)
        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        notifications.awaitText("Notification filter", substring = true)
        notifications.awaitText("Off")

        notifications.openFilterScreenFromSettings()
        notifications.awaitText("Granted")

        notifications.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        notifications.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        notifications.awaitText("Filtered")

        notifications.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        notifications.awaitText("1 app")
    }

    @Test
    fun `typing the digits for a late app leaves it as the only result and OK toggles it`() {
        val zulu = app(ZULU, "Zulu")
        TestDoubles.packageSource.entries = (1..37).map { index ->
            val suffix = index.toString().padStart(2, '0')
            app("com.fake.app$suffix", "App $suffix")
        } + zulu
        TestDoubles.packageSource.notifyChange()
        notifications.waitForIdle()

        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        notifications.openFilterScreenFromSettings()
        notifications.awaitText("App 01")

        // "Zulu" is 9858 on T9 and sorts after all 37 App NN rows.
        for (digit in "9858") notifications.pressHardwareKey(KeyEvent.KEYCODE_0 + (digit - '0'))

        notifications.awaitText("9858")
        notifications.assertTextCount("Zulu", expected = 1)
        notifications.assertTextCount("App 01", expected = 0)
        notifications.assertTextCount("Allowed", expected = 0)
        notifications.assertTextExists("1 app", substring = true)
        // The access row stays above the search results, not filtered away.
        notifications.assertTextExists("Notification access")

        // The late app is now the focused result, so OK toggles it.
        notifications.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        notifications.awaitText("Filtered")
        assertEquals(
            setOf(ZULU),
            onStore({ notifications.waitForIdle() }) { settings.filtered.first() },
        )
    }

    @Test
    fun `without access the settings row says so and the filter screen offers the grant`() {
        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        notifications.awaitText("Access needed")

        notifications.openFilterScreenFromSettings()
        notifications.awaitText("Needed")
    }

    @Test
    fun `the access row opens the system grant screen`() {
        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        notifications.openFilterScreenFromSettings()
        notifications.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        notifications.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(
            FakeNotificationAccess.REQUEST_ACTION,
            TestDoubles.appLauncher.launched.first().action,
        )
    }

    @Test
    fun `granting access flips the settings value`() {
        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        notifications.awaitText("Access needed")

        access.setGranted(true)
        notifications.awaitText("Off")
    }

    @Test
    fun `0 opens the log and the hint is absent when empty`() {
        access.setGranted(true)
        notifications.assertTextAbsent("Filtered (0)")

        notifications.pressHardwareKey(KeyEvent.KEYCODE_0)
        notifications.awaitText("No filtered notifications")
    }

    @Test
    fun `the hint shows a seeded count and opens the log`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        notifications.awaitText("Filtered (1)")

        notifications.clickText("Filtered (1)")
        notifications.awaitText("Ada")
    }

    @Test
    fun `starOnAnEmptyLogDoesNothingAndOnANonEmptyLogAsks`() {
        access.setGranted(true)
        notifications.pressHardwareKey(KeyEvent.KEYCODE_0)
        notifications.awaitText("No filtered notifications")

        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)

        notifications.assertTextAbsent("Clear notifications?")

        // Positive control: the same key on a NON-empty log DOES open the
        // confirm, so the absence above is "nothing to clear" rather than a dead
        // `*` handler. (The sibling `star clears the log after the confirm`
        // covers the full clear; this only needs the dialog to appear.)
        TestDoubles.notificationLog.seed(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        notifications.awaitText("Ada")

        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)

        notifications.awaitText("Clear notifications?")
    }

    @Test
    fun `star clears the log after the confirm`() {
        access.setGranted(true)
        TestDoubles.notificationLog.seed(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        notifications.awaitText("Filtered (1)")
        notifications.pressHardwareKey(KeyEvent.KEYCODE_0)
        notifications.awaitText("Ada")

        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        notifications.awaitText("Clear notifications?")

        // Cancel dismisses without clearing. The dialog is its own window, so
        // activity.dispatchKeyEvent cannot reach it in Robolectric; click it.
        notifications.clickText("Cancel")
        notifications.awaitTextGone("Clear notifications?")
        notifications.awaitText("Ada")

        // Re-open and confirm with the destructive button (the HintBar also says Clear).
        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        notifications.awaitText("Clear notifications?")
        notifications.clickDialogButton("Clear")

        notifications.awaitText("No filtered notifications")
        notifications.assertTextAbsent("Ada")
    }

    private companion object {
        const val ZULU = "com.fake.zulu"
    }
}
