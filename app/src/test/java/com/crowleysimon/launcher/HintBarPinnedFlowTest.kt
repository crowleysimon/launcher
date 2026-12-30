package com.crowleysimon.launcher

import android.view.KeyEvent
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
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
    val launcher = HomeActivityRobot()

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(testApp(CAMERA, "Camera"))
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitUnassigned()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    /** The last hint's bottom sits within a bar's padding of the root bottom. */
    private fun assertPinned(lastHintLabel: String) {
        val root = launcher.composeRule.onRoot().getUnclippedBoundsInRoot()
        val hint = launcher.composeRule.onNodeWithText(lastHintLabel).getUnclippedBoundsInRoot()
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
        launcher.allApps.open()
        assertPinned("Actions")
    }

    @Test
    fun `settings pins its hint bar on adjustable rows`() {
        launcher.settings.open()
        repeat(4) { launcher.press(KeyEvent.KEYCODE_DPAD_DOWN) }
        launcher.settings.awaitChangeHint()
        assertPinned("Change")
    }

    @Test
    fun `rename pins its hint bar`() {
        launcher.appActions.openFromAllApps()
        launcher.press(KeyEvent.KEYCODE_2)
        launcher.rename.awaitOpen()
        // The field opens on the app's name, so Back is the IME's erase key
        // and the bar's last label is Erase.
        launcher.rename.awaitEraseHint()
        assertPinned("Erase")
    }

    private companion object {
        const val CAMERA = "com.example.camera"
    }
}
