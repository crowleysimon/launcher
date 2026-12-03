package com.crowleysimon.launcher

import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The home-role flow: a cold start without the role lands on the explainer, and
 * granting the role while it is showing pops back to the grid.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class DefaultHomeFlowTest {
    init {
        // Runs before the rules; the test graph reads this when it builds.
        FakeHomeRole.initialHeld = false
    }

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        FakeHomeRole.initialHeld = true
        TestDoubles.reset()
    }

    @Test
    fun `a cold start without the role explains how to set it`() {
        composeRule.waitUntilExactlyOneExists(hasText("Set as your home app"), 5_000)
    }

    @Test
    fun `granting the role pops back to the grid`() {
        composeRule.waitUntilExactlyOneExists(hasText("Set as your home app"), 5_000)

        composeRule.runOnUiThread { TestDoubles.homeRole.setHeld(true) }

        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
    }

    @Test
    fun `OK on the explainer asks for the role`() {
        composeRule.waitUntilExactlyOneExists(hasText("Set as your home app"), 5_000)

        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_DPAD_CENTER) }
        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }

        assertEquals(FakeHomeRole.REQUEST_ACTION, TestDoubles.appLauncher.launched.single().action)
        assertEquals(1, TestDoubles.homeRole.requestCount)
    }

    @Test
    fun `a missing role dialog falls back to the home settings screen`() {
        composeRule.waitUntilExactlyOneExists(hasText("Set as your home app"), 5_000)
        TestDoubles.homeRole.intent = null

        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_DPAD_CENTER) }
        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }

        assertEquals(Settings.ACTION_HOME_SETTINGS, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `an unavailable role goes straight to the home settings screen`() {
        composeRule.waitUntilExactlyOneExists(hasText("Set as your home app"), 5_000)
        TestDoubles.homeRole.canRequest = false

        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_DPAD_CENTER) }
        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }

        assertEquals(Settings.ACTION_HOME_SETTINGS, TestDoubles.appLauncher.launched.single().action)
        assertEquals(0, TestDoubles.homeRole.requestCount)
    }

    @Test
    fun `the last resort opens the settings app`() {
        composeRule.waitUntilExactlyOneExists(hasText("Set as your home app"), 5_000)
        TestDoubles.homeRole.canRequest = false
        TestDoubles.appLauncher.failActions = setOf(Settings.ACTION_HOME_SETTINGS)

        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_DPAD_CENTER) }
        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }

        assertEquals(Settings.ACTION_SETTINGS, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `the explainer offers the role, later and manual settings actions`() {
        composeRule.waitUntilExactlyOneExists(hasText("Set as your home app"), 5_000)

        composeRule.waitUntilExactlyOneExists(hasText("Choose home app"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Not now"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Settings › Home app"), 5_000)
    }
}
