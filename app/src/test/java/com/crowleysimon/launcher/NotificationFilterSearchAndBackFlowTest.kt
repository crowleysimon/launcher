package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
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
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    private val access = FakeNotificationAccess(initialGranted = true).also {
        TestDoubles.notificationAccess = it
    }

    private val pump = { composeRule.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app(ALPHA, "Alpha"),
            app(BETA, "Beta"),
            app(GAMMA, "Gamma"),
        )
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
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

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    private fun pressBack() {
        composeRule.activityRule.scenario.onActivity {
            it.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }

    private fun openNotificationFilter() {
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)
        // Row 3 is Notification filter; numbered menu runs it directly.
        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Notification access"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Alpha"), 5_000)
    }

    @Test
    fun `Back erases filter search digits one by one before returning to Settings`() {
        openNotificationFilter()

        // "Gamma" is 42662 on T9; typing "42" filters to Gamma and reveals the Erase hint.
        dispatch(KeyEvent.KEYCODE_4)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("42"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Erase"), 5_000)
        composeRule.onAllNodesWithText("Alpha").assertCountEquals(0)
        composeRule.onAllNodesWithText("Gamma").assertCountEquals(1)

        // First Back erases '2', leaving "4" and staying on Notification filter.
        pressBack()
        composeRule.waitUntilExactlyOneExists(hasText("4"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Notification access"), 5_000)

        // Second Back erases '4', restoring the full list and hiding the Erase hint.
        pressBack()
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Alpha"), 5_000)
        composeRule.onAllNodesWithText("Erase").assertCountEquals(0)

        // Third Back pops back to Settings.
        pressBack()
        composeRule.waitUntilExactlyOneExists(hasText("Settings"), 5_000)
        composeRule.onAllNodesWithText("Notification access").assertCountEquals(0)
    }

    @Test
    fun `leaving Notification filter clears its search query on re-entry`() {
        openNotificationFilter()

        dispatch(KeyEvent.KEYCODE_4)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("42"), 5_000)
        composeRule.onAllNodesWithText("Alpha").assertCountEquals(0)

        // Leave via Home intent without manually erasing the query.
        composeRule.runOnUiThread {
            composeRule.activity.onNewIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            )
        }
        composeRule.waitForIdle()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

        // Re-entering Notification filter starts with an empty query and all apps visible.
        openNotificationFilter()
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Beta"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Gamma"), 5_000)
    }

    @Test
    fun `toggling a filter keeps focus on that app even though filtering re-sorts the list`() {
        openNotificationFilter()

        // Move from Access (0) -> Alpha (1) -> Beta (2) -> Gamma (3).
        repeat(3) { dispatch(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.waitUntilExactlyOneExists(hasText("Gamma") and isSelected(), 5_000)

        // Toggle Gamma ON: Gamma re-sorts above Alpha/Beta, yet focus stays on Gamma by identity.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(
            hasText("Gamma") and hasText("Filtered") and isSelected(),
            5_000,
        )
        assertEquals(setOf(GAMMA), onStore(pump) { settings.filtered.first() })

        // Pressing OK again without moving D-pad toggles Gamma back OFF, proving focus followed it.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Filtered").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(emptySet<String>(), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `Home intent from Rename pops the deep stack and re-enables hardware shortcuts`() {
        onStore(pump) { settings.assignSlot(0, ALPHA) }
        composeRule.waitUntilExactlyOneExists(hasText("1. Alpha"), 5_000)

        // Home (focused on filled tile 0) -> * (HomeMenu) -> 1 (AppActions) -> Rename.
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Actions for Alpha", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_1)
        composeRule.waitUntilExactlyOneExists(hasText("Rename", substring = true), 5_000)

        // Row 3 on a pinned app's AppActions menu is Rename? Use D-pad/number safely by finding Rename.
        // Pinned app actions: 1 Move to slot, 2 Remove from slot, 3 Rename, ...
        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)

        // Home key from Rename must unwind the whole stack back to Home.
        composeRule.runOnUiThread {
            composeRule.activity.onNewIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            )
        }
        composeRule.waitForIdle()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        composeRule.onAllNodesWithText("Rename app").assertCountEquals(0)

        // Hardware shortcuts (disabled while Rename owned the keyboard) must work again on Home.
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }

    private companion object {
        const val ALPHA = "com.example.alpha"
        const val BETA = "com.example.beta"
        const val GAMMA = "com.example.gamma"
    }
}
