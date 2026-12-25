package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.apps.AppEntry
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

/**
 * End-to-end keypad Back unwinding, filter-search query lifecycle, identity-based
 * focus retention across filter re-sorting, and deep-stack Home reset from a text
 * entry screen (`Rename`).
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class NotificationFilterSearchAndBackFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val launcherApp = LauncherAppRobot()

    private val notifications = LauncherNotificationRobot(launcherApp)

    @Inject
    lateinit var settings: SettingsStore

    private val access = FakeNotificationAccess(initialGranted = true).also {
        TestDoubles.notificationAccess = it
    }

    private val pump = { notifications.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app(ALPHA, "Alpha"),
            app(BETA, "Beta"),
            app(GAMMA, "Gamma"),
        )
        TestDoubles.packageSource.notifyChange()
        notifications.awaitTag("tile-0")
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

    private fun openNotificationFilter() {
        notifications.openNotificationFilterFromHome("Alpha")
    }

    @Test
    fun `Back erases filter search digits one by one before returning to Settings`() {
        openNotificationFilter()

        // "Gamma" is 42662 on T9; typing "42" filters to Gamma and reveals the Erase hint.
        notifications.pressHardwareKey(KeyEvent.KEYCODE_4)
        notifications.pressHardwareKey(KeyEvent.KEYCODE_2)
        notifications.awaitText("42")
        notifications.awaitText("Erase")
        notifications.assertTextCount("Alpha", expected = 0)
        notifications.assertTextCount("Gamma", expected = 1)

        // First Back erases '2', leaving "4" and staying on Notification filter.
        notifications.pressBack()
        notifications.awaitText("4")
        notifications.awaitText("Notification access")

        // Second Back erases '4', restoring the full list and hiding the Erase hint.
        notifications.pressBack()
        notifications.awaitText("Type digits to search")
        notifications.awaitText("Alpha")
        notifications.assertTextCount("Erase", expected = 0)

        // Third Back pops back to Settings.
        notifications.pressBack()
        notifications.awaitText("Settings")
        notifications.assertTextCount("Notification access", expected = 0)
    }

    @Test
    fun `leaving Notification filter clears its search query on re-entry`() {
        openNotificationFilter()

        notifications.pressHardwareKey(KeyEvent.KEYCODE_4)
        notifications.pressHardwareKey(KeyEvent.KEYCODE_2)
        notifications.awaitText("42")
        notifications.assertTextCount("Alpha", expected = 0)

        // Leave via Home intent without manually erasing the query.
        notifications.sendHomeIntent()
        notifications.awaitTag("tile-0")

        // Re-entering Notification filter starts with an empty query and all apps visible.
        openNotificationFilter()
        notifications.awaitText("Type digits to search")
        notifications.awaitText("Beta")
        notifications.awaitText("Gamma")
    }

    @Test
    fun `toggling a filter keeps focus on that app even though filtering re-sorts the list`() {
        openNotificationFilter()

        // Move from Access (0) -> Alpha (1) -> Beta (2) -> Gamma (3).
        repeat(3) { notifications.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        notifications.awaitSelectedText("Gamma")

        // Toggle Gamma ON: Gamma re-sorts above Alpha/Beta, yet focus stays on Gamma by identity.
        notifications.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        notifications.awaitSelectedText("Gamma", alsoContaining = "Filtered")
        assertEquals(setOf(GAMMA), onStore(pump) { settings.filtered.first() })

        // Pressing OK again without moving D-pad toggles Gamma back OFF, proving focus followed it.
        notifications.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        notifications.awaitTextGone("Filtered")
        assertEquals(emptySet<String>(), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `Home intent from Rename pops the deep stack and re-enables hardware shortcuts`() {
        onStore(pump) { settings.assignSlot(0, ALPHA) }
        notifications.awaitText("1. Alpha")

        // Home (focused on filled tile 0) -> * (HomeMenu) -> 1 (AppActions) -> Rename.
        notifications.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        notifications.awaitText("Actions for Alpha", substring = true)

        notifications.pressHardwareKey(KeyEvent.KEYCODE_1)
        notifications.awaitText("Rename", substring = true)

        // Row 3 on a pinned app's AppActions menu is Rename? Use D-pad/number safely by finding Rename.
        // Pinned app actions: 1 Move to slot, 2 Remove from slot, 3 Rename, ...
        notifications.pressHardwareKey(KeyEvent.KEYCODE_3)
        notifications.awaitText("Rename app")

        // Home key from Rename must unwind the whole stack back to Home.
        notifications.sendHomeIntent()
        notifications.awaitTag("tile-0")
        notifications.assertTextCount("Rename app", expected = 0)

        // Hardware shortcuts (disabled while Rename owned the keyboard) must work again on Home.
        notifications.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        notifications.awaitText("Type digits to search")
    }

    private companion object {
        const val ALPHA = "com.example.alpha"
        const val BETA = "com.example.beta"
        const val GAMMA = "com.example.gamma"
    }
}
