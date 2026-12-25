package com.crowleysimon.launcher

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.RealAppLauncherRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.dialog.DialogKeysRobot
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
 * reach it (guidelines §4). What does reach it is the **non-`v2`** compose rule,
 * now owned by [DialogKeysRobot]: `performKeyInput` on a node inside the dialog
 * delivers to the focused dialog window, which the `v2` rule does not do
 * (verified family-wide 2026-09-30).
 *
 * What stays device-owned: whether Call falls through to the screen's global
 * Call action behind the modal — the JVM cannot observe the window that did not
 * receive an event. That half stays on `docs/device-checklist.md`.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class DialogKeysFlowTest {

    @get:Rule(order = 0)
    val realLauncher = RealAppLauncherRule()

    @get:Rule(order = 1)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 2)
    val dialog = DialogKeysRobot()

    init {
        // The log's clear dialog needs rows, which need the grant.
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        dialog.setUpCatalogue()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun application() = ApplicationProvider.getApplicationContext<Application>()

    private fun nextStartedIntent(): Intent? =
        shadowOf(application()).peekNextStartedActivity()

    @Test
    fun `cancel holds initial focus and OK on the confirm starts the real delete`() {
        dialog.openUninstallDialog()

        dialog.assertCancelFocused()

        dialog.pressRightOnCancel()
        dialog.assertConfirmFocused()

        dialog.pressCenterOnConfirm()

        val started = nextStartedIntent()
        assertEquals(Intent.ACTION_DELETE, started?.action)
        assertEquals("package:$CAMERA", started?.data?.toString())
    }

    @Test
    fun `the D-pad walks back to cancel where OK dismisses and launches nothing`() {
        dialog.openUninstallDialog()

        dialog.pressRightOnCancel()
        dialog.assertConfirmFocused()
        dialog.pressLeftOnConfirm()
        dialog.assertCancelFocused()

        dialog.pressCenterOnCancel()

        dialog.awaitUninstallDismissed()
        assertNull("cancel must not launch anything", nextStartedIntent())
        dialog.assertAppActionsVisible()
    }

    @Test
    fun `Call while the dialog is open neither confirms nor dismisses`() {
        dialog.openUninstallDialog()
        dialog.assertCancelFocused()

        dialog.pressCallOnCancel()

        dialog.assertUninstallDisplayed()
        assertNull("Call must not launch the uninstall", nextStartedIntent())
    }

    @Test
    fun `the clear-log dialog is D-pad navigable and OK on Clear empties the log`() {
        dialog.openClearLogDialog(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
        )

        dialog.assertCancelFocused()
        dialog.pressRightOnCancel()
        dialog.assertClearFocused()
        dialog.pressCenterOnClear()

        dialog.assertLogCleared()
        assertTrue(TestDoubles.notificationLog.entries.value.isEmpty())
    }

    private companion object {
        const val CAMERA = DialogKeysRobot.CAMERA
    }
}
