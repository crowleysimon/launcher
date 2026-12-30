package com.crowleysimon.launcher

import android.view.KeyEvent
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
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val access = FakeNotificationAccess(initialGranted = true).also {
        TestDoubles.notificationAccess = it
    }

    private val pump = { launcher.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp(ALPHA, "Alpha"),
            testApp(BETA, "Beta"),
            testApp(GAMMA, "Gamma"),
        )
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `Back erases filter search digits one by one before returning to Settings`() {
        launcher.notificationFilter.openFromHome("Alpha")

        // "Gamma" is 42662 on T9; typing "42" filters to Gamma and reveals the Erase hint.
        launcher.typeDigits("42")
        launcher.notificationFilter.awaitQuery("42")
        launcher.notificationFilter.awaitEraseHint()
        launcher.notificationFilter.assertAppAbsent("Alpha")
        launcher.notificationFilter.assertSingleApp("Gamma")

        // First Back erases '2', leaving "4" and staying on Notification filter.
        launcher.pressBack()
        launcher.notificationFilter.awaitQuery("4")
        launcher.notificationFilter.awaitOpen()

        // Second Back erases '4', restoring the full list and hiding the Erase hint.
        launcher.pressBack()
        launcher.notificationFilter.awaitSearchPrompt()
        launcher.notificationFilter.awaitApp("Alpha")
        launcher.notificationFilter.assertEraseHintAbsent()

        // Third Back pops back to Settings.
        launcher.pressBack()
        launcher.settings.awaitHeader()
        launcher.notificationFilter.assertAbsent()
    }

    @Test
    fun `leaving Notification filter clears its search query on re-entry`() {
        launcher.notificationFilter.openFromHome("Alpha")

        launcher.typeDigits("42")
        launcher.notificationFilter.awaitQuery("42")
        launcher.notificationFilter.assertAppAbsent("Alpha")

        // Leave via Home intent without manually erasing the query.
        launcher.sendHomeIntent()
        launcher.home.awaitTile()

        // Re-entering Notification filter starts with an empty query and all apps visible.
        launcher.notificationFilter.openFromHome("Alpha")
        launcher.notificationFilter.awaitSearchPrompt()
        launcher.notificationFilter.awaitApp("Beta")
        launcher.notificationFilter.awaitApp("Gamma")
    }

    @Test
    fun `toggling a filter keeps focus on that app even though filtering re-sorts the list`() {
        launcher.notificationFilter.openFromHome("Alpha")

        // Move from Access (0) -> Alpha (1) -> Beta (2) -> Gamma (3).
        repeat(3) { launcher.press(KeyEvent.KEYCODE_DPAD_DOWN) }
        launcher.notificationFilter.awaitSelectedApp("Gamma")

        // Toggle Gamma ON: Gamma re-sorts above Alpha/Beta, yet focus stays on Gamma by identity.
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.notificationFilter.awaitSelectedApp("Gamma", filtered = true)
        assertEquals(setOf(GAMMA), onStore(pump) { settings.filtered.first() })

        // Pressing OK again without moving D-pad toggles Gamma back OFF, proving focus followed it.
        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.notificationFilter.awaitNoFilteredRows()
        assertEquals(emptySet<String>(), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `Home intent from Rename pops the deep stack and re-enables hardware shortcuts`() {
        onStore(pump) { settings.assignSlot(0, ALPHA) }
        launcher.home.awaitPinned(1, "Alpha")

        // Home (focused on filled tile 0) -> * (HomeMenu) -> 1 (AppActions) -> Rename.
        launcher.press(KeyEvent.KEYCODE_STAR)
        launcher.home.awaitHomeMenu("Alpha")

        launcher.press(KeyEvent.KEYCODE_1)
        launcher.appActions.awaitRenameAction()

        // Row 3 on a pinned app's AppActions menu is Rename? Use D-pad/number safely by finding Rename.
        // Pinned app actions: 1 Move to slot, 2 Remove from slot, 3 Rename, ...
        launcher.press(KeyEvent.KEYCODE_3)
        launcher.rename.awaitOpen()

        // Home key from Rename must unwind the whole stack back to Home.
        launcher.sendHomeIntent()
        launcher.home.awaitTile()
        launcher.rename.assertAbsent()

        // Hardware shortcuts (disabled while Rename owned the keyboard) must work again on Home.
        launcher.allApps.open()
    }

    private companion object {
        const val ALPHA = "com.example.alpha"
        const val BETA = "com.example.beta"
        const val GAMMA = "com.example.gamma"
    }
}
