package com.crowleysimon.launcher

import android.view.WindowManager
import com.crowleysimon.launcher.testing.robots.actions.MainActivitySmokeRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class MainActivitySmokeTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val mainActivity = MainActivitySmokeRobot()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun `the activity renders the home screen`() {
        mainActivity.assertHomeRendered()
    }

    @Test
    fun `the window asks the system to show the wallpaper behind it`() {
        val flags = mainActivity.windowFlags()

        assertTrue(flags and WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER != 0)
    }
}
