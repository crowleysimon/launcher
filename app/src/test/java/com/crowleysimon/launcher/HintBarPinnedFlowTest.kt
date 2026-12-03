package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FAM-12: the HintBar is pinned to the bottom of every screen.
 *
 * Tier 3 covered the geometry for Rename only; the other screens' weighted
 * roots were structurally present but unasserted. Each test navigates to a
 * real screen and measures the last hint's bottom against the root bottom at
 * the 270 x 360 target — a screen root that wraps its content floats the bar
 * into the middle of the window.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class HintBarPinnedFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    init {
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

    /** The last hint's bottom sits within a bar's padding of the root bottom. */
    private fun assertPinned(lastHintLabel: String) {
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val hint = composeRule.onNodeWithText(lastHintLabel).getUnclippedBoundsInRoot()
        val gap = (root.bottom - hint.bottom).value
        assertTrue(
            "'$lastHintLabel' ends ${"%.0f".format(gap)}dp above the root bottom " +
                "(${root.bottom}); the screen root is not handing it the window bottom",
            gap < 16f,
        )
    }

    @Test
    fun `home pins its hint bar`() {
        assertPinned("Dialer")
    }

    @Test
    fun `all apps pins its hint bar`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        assertPinned("Actions")
    }

    @Test
    fun `settings pins its hint bar on adjustable rows`() {
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Settings"), 5_000)
        repeat(4) { dispatch(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.waitUntilExactlyOneExists(hasText("Change"), 5_000)
        assertPinned("Change")
    }

    @Test
    fun `rename pins its hint bar`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
        // The field opens on the app's name, so Back is the IME's erase key
        // and the bar's last label is Erase.
        composeRule.waitUntilExactlyOneExists(hasText("Erase"), 5_000)
        assertPinned("Erase")
    }

    private companion object {
        const val CAMERA = "com.example.camera"
    }
}
