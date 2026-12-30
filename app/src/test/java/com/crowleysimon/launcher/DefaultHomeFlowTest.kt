package com.crowleysimon.launcher

import android.provider.Settings
import android.view.KeyEvent
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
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
    val launcher = HomeActivityRobot()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        FakeHomeRole.initialHeld = true
        TestDoubles.reset()
    }

    private fun pressExplainerOkAndAwaitLaunch() {
        launcher.pressRaw(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.awaitAppLaunch()
    }

    @Test
    fun `a cold start without the role explains how to set it`() {
        launcher.defaultHome.awaitExplainer()
    }

    @Test
    fun `granting the role pops back to the grid`() {
        launcher.defaultHome.awaitExplainer()

        launcher.runOnUiThread { TestDoubles.homeRole.setHeld(true) }

        launcher.home.awaitTile()
    }

    @Test
    fun `OK on the explainer asks for the role`() {
        launcher.defaultHome.awaitExplainer()

        pressExplainerOkAndAwaitLaunch()

        assertEquals(FakeHomeRole.REQUEST_ACTION, TestDoubles.appLauncher.launched.single().action)
        assertEquals(1, TestDoubles.homeRole.requestCount)
    }

    @Test
    fun `a missing role dialog falls back to the home settings screen`() {
        launcher.defaultHome.awaitExplainer()
        TestDoubles.homeRole.intent = null

        pressExplainerOkAndAwaitLaunch()

        assertEquals(Settings.ACTION_HOME_SETTINGS, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `an unavailable role goes straight to the home settings screen`() {
        launcher.defaultHome.awaitExplainer()
        TestDoubles.homeRole.canRequest = false

        pressExplainerOkAndAwaitLaunch()

        assertEquals(Settings.ACTION_HOME_SETTINGS, TestDoubles.appLauncher.launched.single().action)
        assertEquals(0, TestDoubles.homeRole.requestCount)
    }

    @Test
    fun `the last resort opens the settings app`() {
        launcher.defaultHome.awaitExplainer()
        TestDoubles.homeRole.canRequest = false
        TestDoubles.appLauncher.failActions = setOf(Settings.ACTION_HOME_SETTINGS)

        pressExplainerOkAndAwaitLaunch()

        assertEquals(Settings.ACTION_SETTINGS, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `the explainer offers the role, later and manual settings actions`() {
        launcher.defaultHome.awaitExplainer()

        launcher.defaultHome.awaitExplainerActions()
    }
}
