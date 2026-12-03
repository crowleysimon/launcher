package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.crowleysimon.launcher.apps.AppEntry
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
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.example.launcher", "Launcher"),
            app("com.example.camera", "Camera"),
        )
        TestDoubles.packageSource.notifyChange()
        composeRule.waitForIdle()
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

    @Test
    fun `an install while the list is open adds the app`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)

        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries +
            app("com.example.maps", "Maps")
        TestDoubles.packageSource.notifyChange()

        composeRule.waitUntilExactlyOneExists(hasText("Maps"), 5_000)
    }

    @Test
    fun `an uninstall while home is visible leaves a safe placeholder`() {
        // Pin Camera to slot 1 through the real assign flow.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Slot 1 · Choose an app"), 5_000)
        dispatch(KeyEvent.KEYCODE_2)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Camera"), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("1. Camera"), 5_000)

        // The app vanishes (uninstall/disable) while Home is showing.
        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries
            .filterNot { it.packageName == "com.example.camera" }
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Camera", substring = true)).fetchSemanticsNodes().isEmpty()
        }

        // Slot 1 now renders placeholders and pressing 1 must not crash or launch.
        composeRule.onAllNodes(hasText("Assign", substring = true)).assertCountEquals(9)
        dispatch(KeyEvent.KEYCODE_1)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
    }

    @Test
    fun `typing through a refresh keeps the query`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)

        dispatch(KeyEvent.KEYCODE_5)
        TestDoubles.packageSource.notifyChange()
        dispatch(KeyEvent.KEYCODE_2)

        composeRule.waitUntilExactlyOneExists(hasText("52"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Launcher"), 5_000)
    }
}
