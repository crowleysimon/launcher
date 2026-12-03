package com.crowleysimon.launcher

import android.content.Intent
import android.content.pm.ActivityInfo
import android.view.KeyEvent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.launcher.apps.AppEntry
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
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app(LAUNCHER, "Launcher"),
            app(CAMERA, "Camera"),
        )
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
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

    private fun recreate() {
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
    }

    @Test
    fun allAppsKeepsQueryAfterRecreation() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        dispatch(KeyEvent.KEYCODE_5)
        dispatch(KeyEvent.KEYCODE_2)

        composeRule.waitUntilExactlyOneExists(hasText("52"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Launcher"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("1 app", substring = true), 5_000)

        recreate()

        composeRule.waitUntilExactlyOneExists(hasText("52"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("1 app", substring = true), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Launcher") and isSelected(), 5_000)
    }

    @Test
    fun settingsKeepsSelectedRowAfterRecreation() {
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)
        repeat(5) { dispatch(KeyEvent.KEYCODE_DPAD_DOWN) }

        composeRule.waitUntilExactlyOneExists(
            hasText("6 Wallpaper dim", substring = true) and isSelected(),
            5_000,
        )

        recreate()

        composeRule.waitUntilExactlyOneExists(
            hasText("6 Wallpaper dim", substring = true) and isSelected(),
            5_000,
        )
    }

    @Test
    fun freshStartLandsOnTheRoot() {
        composeRule.onNodeWithTag("tile-0").assertExists()
        composeRule.onNodeWithText("Type digits to search").assertDoesNotExist()
    }

    @Test
    fun theActivityDoesNotOptOutOfSavedState() {
        val info = composeRule.activity.packageManager.getActivityInfo(
            composeRule.activity.componentName,
            0,
        )

        assertEquals(0, info.flags and ActivityInfo.FLAG_STATE_NOT_NEEDED)
    }

    private companion object {
        const val LAUNCHER = "com.example.launcher"
        const val CAMERA = "com.example.camera"
    }
}
