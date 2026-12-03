package com.crowleysimon.launcher

import android.app.Application
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.RealAppLauncherRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * FAM-13 and FAM-14: the confirm dialog's key map, driven through the app's own
 * dialog and the real launcher.
 *
 * The dialog renders in its own window, so `Activity.dispatchKeyEvent` cannot
 * reach it (guidelines §4). What does reach it is the **non-`v2`** compose rule:
 * `performKeyInput` on a node inside the dialog delivers to the focused dialog
 * window, which the `v2` rule does not do (verified family-wide 2026-09-30).
 * This class is the one place that rule is used for an activity-hosted test; it
 * is deprecated, so the suppression is deliberate — if `v2` ever becomes the
 * only option this key path returns to device-only.
 *
 * What stays device-owned: whether Call falls through to the screen's global
 * Call action behind the modal — the JVM cannot observe the window that did not
 * receive an event. That half stays on `docs/device-checklist.md`.
 */
// `createAndroidComposeRule` (non-`v2`) is deprecated in favour of
// `junit4.v2.createAndroidComposeRule`, but the v2 rule does not deliver key
// input to the dialog's window (see the KDoc above), so the deprecation is
// knowingly accepted until v2 can route dialog keys.
@Suppress("DEPRECATION")
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class DialogKeysFlowTest {

    @get:Rule(order = 0)
    val realLauncher = RealAppLauncherRule()

    @get:Rule(order = 1)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<MainActivity>()

    init {
        // The log's clear dialog needs rows, which need the grant.
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app(CAMERA, "Camera"))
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

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    private fun application() = ApplicationProvider.getApplicationContext<Application>()

    private fun nextStartedIntent(): Intent? =
        shadowOf(application()).peekNextStartedActivity()

    /** `#`, `*`, then row 6 (Uninstall) and the confirm is up. */
    private fun openUninstallDialog() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)
        dispatch(KeyEvent.KEYCODE_6)
        composeRule.waitUntilExactlyOneExists(hasText("Uninstall?"), 5_000)
    }

    private fun confirmButton() = composeRule.onNode(
        hasText("Uninstall") and hasAnyAncestor(isDialog()),
    )

    @Test
    fun `cancel holds initial focus and OK on the confirm starts the real delete`() {
        openUninstallDialog()

        composeRule.onNodeWithText("Cancel").assertIsFocused()

        composeRule.onNodeWithText("Cancel").performKeyInput { pressKey(Key.DirectionRight) }
        confirmButton().assertIsFocused()

        confirmButton().performKeyInput { pressKey(Key.DirectionCenter) }

        val started = nextStartedIntent()
        assertEquals(Intent.ACTION_DELETE, started?.action)
        assertEquals("package:$CAMERA", started?.data?.toString())
    }

    @Test
    fun `the D-pad walks back to cancel where OK dismisses and launches nothing`() {
        openUninstallDialog()

        composeRule.onNodeWithText("Cancel").performKeyInput { pressKey(Key.DirectionRight) }
        confirmButton().assertIsFocused()
        confirmButton().performKeyInput { pressKey(Key.DirectionLeft) }
        composeRule.onNodeWithText("Cancel").assertIsFocused()

        composeRule.onNodeWithText("Cancel").performKeyInput { pressKey(Key.DirectionCenter) }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Uninstall?")).fetchSemanticsNodes().isEmpty()
        }
        assertNull("cancel must not launch anything", nextStartedIntent())
        composeRule.onNodeWithText("App actions").assertExists()
    }

    @Test
    fun `Call while the dialog is open neither confirms nor dismisses`() {
        openUninstallDialog()
        composeRule.onNodeWithText("Cancel").assertIsFocused()

        composeRule.onNodeWithText("Cancel").performKeyInput { pressKey(Key.Call) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Uninstall?").assertIsDisplayed()
        assertNull("Call must not launch the uninstall", nextStartedIntent())
    }

    @Test
    fun `the clear-log dialog is D-pad navigable and OK on Clear empties the log`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
        )
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (1)"), 5_000)

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Clear notifications?"), 5_000)

        composeRule.onNodeWithText("Cancel").assertIsFocused()
        composeRule.onNodeWithText("Cancel").performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.onNode(hasText("Clear") and hasAnyAncestor(isDialog())).assertIsFocused()
        composeRule.onNode(hasText("Clear") and hasAnyAncestor(isDialog()))
            .performKeyInput { pressKey(Key.DirectionCenter) }

        composeRule.waitUntilExactlyOneExists(hasText("No filtered notifications"), 5_000)
        assertTrue(TestDoubles.notificationLog.entries.value.isEmpty())
    }

    private companion object {
        const val CAMERA = "com.example.camera"
    }
}
