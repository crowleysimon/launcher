package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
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

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class NotificationFilterFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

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
        composeRule.waitForIdle()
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

    @Test
    fun `settings shows the filter value and the filter screen toggles an app`() {
        access.setGranted(true)
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Notification filter", substring = true), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Off"), 5_000)

        openFilterScreen()
        composeRule.waitUntilExactlyOneExists(hasText("Granted"), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Filtered"), 5_000)

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("1 app"), 5_000)
    }

    @Test
    fun `typing the digits for a late app leaves it as the only result and OK toggles it`() {
        val zulu = app(ZULU, "Zulu")
        TestDoubles.packageSource.entries = (1..37).map { index ->
            val suffix = index.toString().padStart(2, '0')
            app("com.fake.app$suffix", "App $suffix")
        } + zulu
        TestDoubles.packageSource.notifyChange()
        composeRule.waitForIdle()

        dispatch(KeyEvent.KEYCODE_STAR)
        openFilterScreen()
        composeRule.waitUntilExactlyOneExists(hasText("App 01"), 5_000)

        // "Zulu" is 9858 on T9 and sorts after all 37 App NN rows.
        for (digit in "9858") dispatch(KeyEvent.KEYCODE_0 + (digit - '0'))

        composeRule.waitUntilExactlyOneExists(hasText("9858"), 5_000)
        composeRule.onAllNodesWithText("Zulu").assertCountEquals(1)
        composeRule.onAllNodesWithText("App 01").assertCountEquals(0)
        composeRule.onAllNodesWithText("Allowed").assertCountEquals(0)
        composeRule.onNodeWithText("1 app", substring = true).assertExists()
        // The access row stays above the search results, not filtered away.
        composeRule.onNodeWithText("Notification access").assertExists()

        // The late app is now the focused result, so OK toggles it.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Filtered"), 5_000)
        assertEquals(
            setOf(ZULU),
            onStore({ composeRule.waitForIdle() }) { settings.filtered.first() },
        )
    }

    @Test
    fun `without access the settings row says so and the filter screen offers the grant`() {
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Access needed"), 5_000)

        openFilterScreen()
        composeRule.waitUntilExactlyOneExists(hasText("Needed"), 5_000)
    }

    @Test
    fun `the access row opens the system grant screen`() {
        dispatch(KeyEvent.KEYCODE_STAR)
        openFilterScreen()
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(
            FakeNotificationAccess.REQUEST_ACTION,
            TestDoubles.appLauncher.launched.first().action,
        )
    }

    @Test
    fun `granting access flips the settings value`() {
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Access needed"), 5_000)

        access.setGranted(true)
        composeRule.waitUntilExactlyOneExists(hasText("Off"), 5_000)
    }

    @Test
    fun `0 opens the log and the hint is absent when empty`() {
        access.setGranted(true)
        composeRule.onNodeWithText("Filtered (0)").assertDoesNotExist()

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("No filtered notifications"), 5_000)
    }

    @Test
    fun `the hint shows a seeded count and opens the log`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (1)"), 5_000)

        composeRule.onNodeWithText("Filtered (1)").performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)
    }

    @Test
    fun `starOnAnEmptyLogDoesNothingAndOnANonEmptyLogAsks`() {
        access.setGranted(true)
        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("No filtered notifications"), 5_000)

        dispatch(KeyEvent.KEYCODE_STAR)

        composeRule.onNodeWithText("Clear notifications?").assertDoesNotExist()

        // Positive control: the same key on a NON-empty log DOES open the
        // confirm, so the absence above is "nothing to clear" rather than a dead
        // `*` handler. (The sibling `star clears the log after the confirm`
        // covers the full clear; this only needs the dialog to appear.)
        TestDoubles.notificationLog.seed(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)

        dispatch(KeyEvent.KEYCODE_STAR)

        composeRule.waitUntilExactlyOneExists(hasText("Clear notifications?"), 5_000)
    }

    @Test
    fun `star clears the log after the confirm`() {
        access.setGranted(true)
        TestDoubles.notificationLog.seed(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (1)"), 5_000)
        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)

        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Clear notifications?"), 5_000)

        // Cancel dismisses without clearing. The dialog is its own window, so
        // activity.dispatchKeyEvent cannot reach it in Robolectric; click it.
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Clear notifications?").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)

        // Re-open and confirm with the destructive button (the HintBar also says Clear).
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Clear notifications?"), 5_000)
        composeRule.onNode(hasText("Clear") and hasAnyAncestor(isDialog())).performClick()

        composeRule.waitUntilExactlyOneExists(hasText("No filtered notifications"), 5_000)
        composeRule.onNodeWithText("Ada").assertDoesNotExist()
    }

    private fun openFilterScreen() {
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Notification access"), 5_000)
    }

    private companion object {
        const val ZULU = "com.fake.zulu"
    }
}
