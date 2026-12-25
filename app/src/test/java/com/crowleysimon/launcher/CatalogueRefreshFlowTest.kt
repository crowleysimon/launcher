package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.storage.CatalogueRefreshFlowRobot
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
 * The catalogue changing underneath the UI: installs appear, uninstalls leave
 * placeholders, and a refresh mid-typing never loses the query. These are the
 * Review Focus inputs the unit suites do not exercise end to end.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class CatalogueRefreshFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = CatalogueRefreshFlowRobot()

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.example.launcher", "Launcher"),
            app("com.example.camera", "Camera"),
        )
        TestDoubles.packageSource.notifyChange()
        composeRule.waitForIdle()
        composeRule.awaitTag("tile-0")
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

    @Test
    fun `an install while the list is open adds the app`() {
        composeRule.press(KeyEvent.KEYCODE_POUND)
        composeRule.awaitText("Type digits to search")

        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries +
            app("com.example.maps", "Maps")
        TestDoubles.packageSource.notifyChange()

        composeRule.awaitText("Maps")
    }

    @Test
    fun `an uninstall while home is visible leaves a safe placeholder`() {
        // Pin Camera to slot 1 through the real assign flow.
        composeRule.press(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitText("Slot 1 · Choose an app")
        composeRule.press(KeyEvent.KEYCODE_2)
        composeRule.press(KeyEvent.KEYCODE_2)
        composeRule.awaitText("Camera")
        composeRule.press(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitTag("tile-0")
        composeRule.awaitText("1. Camera")

        // The app vanishes (uninstall/disable) while Home is showing.
        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries
            .filterNot { it.packageName == "com.example.camera" }
        TestDoubles.packageSource.notifyChange()
        composeRule.awaitNoText("Camera", substring = true)

        // Slot 1 now renders placeholders and pressing 1 must not crash or launch.
        composeRule.assertTextCount("Assign", 9, substring = true)
        composeRule.press(KeyEvent.KEYCODE_1)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
        composeRule.awaitTag("tile-0")
    }

    @Test
    fun `typing through a refresh keeps the query`() {
        composeRule.press(KeyEvent.KEYCODE_POUND)
        composeRule.awaitText("Type digits to search")

        composeRule.press(KeyEvent.KEYCODE_5)
        TestDoubles.packageSource.notifyChange()
        composeRule.press(KeyEvent.KEYCODE_2)

        composeRule.awaitText("52")
        composeRule.awaitText("Launcher")
    }
}
