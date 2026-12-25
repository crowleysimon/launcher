package com.crowleysimon.launcher

import android.content.pm.ActivityInfo
import android.view.KeyEvent
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.homeactivity.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.homeactivity.testApp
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
 * DEF-11: the navigator stack and the screen state on top of it must survive an
 * activity recreation, just as they must survive the low-memory process kills
 * that are routine on the target handset.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class StateRestorationFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val app = LauncherAppRobot()

    private val launcher = HomeActivityRobot(app)

    @Before
    fun setUp() {
        hiltRule.inject()
        launcher.givenApps(
            testApp(LAUNCHER, "Launcher"),
            testApp(CAMERA, "Camera"),
        )
        launcher.home.awaitTile()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun allAppsKeepsQueryAfterRecreation() {
        launcher.allApps.open()
        launcher.typeDigits("52")

        launcher.allApps.awaitQuery("52")
        launcher.allApps.awaitApp("Launcher")
        launcher.allApps.awaitResultCount("1 app")

        launcher.recreate()

        launcher.allApps.awaitQuery("52")
        launcher.allApps.awaitResultCount("1 app")
        launcher.allApps.awaitExactlyOneSelectedApp("Launcher")
    }

    @Test
    fun settingsKeepsSelectedRowAfterRecreation() {
        launcher.settings.openToDefaultHome()
        repeat(5) { launcher.press(KeyEvent.KEYCODE_DPAD_DOWN) }

        launcher.settings.awaitRowSelected("6 Wallpaper dim")

        launcher.recreate()

        launcher.settings.awaitRowSelected("6 Wallpaper dim")
    }

    @Test
    fun freshStartLandsOnTheRoot() {
        launcher.home.assertTileExists()
        launcher.allApps.assertSearchPromptDoesNotExist()
    }

    @Test
    fun theActivityDoesNotOptOutOfSavedState() {
        val flags = launcher.activityInfoFlags()

        assertEquals(0, flags and ActivityInfo.FLAG_STATE_NOT_NEEDED)
    }

    private companion object {
        const val LAUNCHER = "com.example.launcher"
        const val CAMERA = "com.example.camera"
    }
}
