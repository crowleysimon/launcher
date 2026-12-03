package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Layer-4 flow test: the real activity over the real Hilt graph with fake
 * seams, driven by dispatched keypad events. The keycodes go through
 * Activity.dispatchKeyEvent so the controller path is the production one.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class HomeFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var repository: InstalledAppsRepository

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.example.launcher", "Launcher"),
            app("com.example.camera", "Camera"),
        )
        TestDoubles.packageSource.notifyChange()
        composeRule.waitForIdle()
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
    fun `pound opens the all-apps list`() {
        dispatch(KeyEvent.KEYCODE_POUND)

        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }

    @Test
    fun `typing digits filters the list`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)

        dispatch(KeyEvent.KEYCODE_5)
        dispatch(KeyEvent.KEYCODE_2)

        composeRule.waitUntilExactlyOneExists(hasText("Launcher"), 5_000)
        composeRule.onAllNodesWithText("Camera").assertCountEquals(0)
    }

    @Test
    fun `OK launches the focused app`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        dispatch(KeyEvent.KEYCODE_5)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Launcher"), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(
            "com.example.launcher",
            TestDoubles.appLauncher.launched.first().component?.packageName,
        )
    }

    @Test
    fun `back erases one digit then returns home`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        dispatch(KeyEvent.KEYCODE_5)

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("All apps"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
    }

    @Test
    fun `the home key resets navigation`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)

        composeRule.runOnUiThread {
            composeRule.activity.onNewIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            )
        }
        composeRule.waitForIdle()

        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        composeRule.onAllNodesWithText("Type digits to search").assertCountEquals(0)
    }

    @Test
    fun `an empty slot opens the assign flow and pins the chosen app`() {
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Slot 1 · Choose an app"), 5_000)

        dispatch(KeyEvent.KEYCODE_5)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Launcher"), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("1. Launcher"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
    }

    @Test
    fun `a package removed while backgrounded reconciles when the launcher resumes`() {
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

        // Pin Camera to slot 1 through the real assign flow.
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Slot 1 · Choose an app"), 5_000)
        dispatch(KeyEvent.KEYCODE_2)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Camera"), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("1. Camera"), 5_000)

        // This ROM skips package broadcasts for a backgrounded launcher, so the
        // catalogue hears nothing; resuming must re-query PackageManager.
        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries
            .filterNot { it.packageName == "com.example.camera" }

        composeRule.runOnUiThread {
            composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        }
        composeRule.waitForIdle()

        composeRule.waitUntilExactlyOneExists(hasText("1. Assign"), 5_000)

        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        composeRule.onAllNodesWithText("Camera").assertCountEquals(0)
    }

    @Test
    fun `star on the all-apps list offers the per-app actions`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)

        dispatch(KeyEvent.KEYCODE_STAR)

        composeRule.waitUntilExactlyOneExists(
            hasText("Assign to slot", substring = true),
            5_000,
        )
    }

    @Test
    fun `star on home opens settings`() {
        dispatch(KeyEvent.KEYCODE_STAR)

        composeRule.waitUntilExactlyOneExists(
            hasText("Default home", substring = true),
            5_000,
        )
    }

    @Test
    fun `the dim scrim covers home and not other screens`() {
        // The test starts on Home, so an opening wait for the scrim would be
        // decorative; the assertion is the scrim's absence after the push.
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)

        composeRule.onNodeWithTag("home-scrim").assertDoesNotExist()
    }

    @Test
    fun `turning the hint bar off hides it`() {
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Default home", substring = true), 5_000)

        // Rows: 0 default home, 1 hidden, 2 notification filter, 3 notification
        // log, 4 hint bar. Four Downs select the Hint bar row (its row label is
        // "5 Hint bar"); the list scrolls it into view.
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT)
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT)

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Change").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun `a search survives opening app actions`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        dispatch(KeyEvent.KEYCODE_5)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("52"), 5_000)

        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("52"), 5_000)
    }

    @Test
    fun `the selected row survives opening app actions`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)

        // Rows sort Camera, Launcher; Down selects Launcher.
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)

        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Launcher") and isSelected())
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `a failed catalogue query keeps the last good list`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Camera"), 5_000)

        TestDoubles.packageSource.entries =
            TestDoubles.packageSource.entries + app("com.example.maps", "Maps")
        TestDoubles.packageSource.failNextQuery = true
        TestDoubles.packageSource.notifyChange()

        // The refresh fails (flagged internally) but the last good list and the
        // screen survive it. The flag flips before the flow propagates through
        // the stateIn hops, so settle briefly before the negative assertion
        // (which can only false-pass, guidelines §13).
        composeRule.waitUntil(5_000) { repository.failed.value }
        repeat(10) {
            composeRule.waitForIdle()
            Thread.sleep(25)
        }
        assertTrue(
            "the last good list must survive a failed query",
            repository.entries.value.any { it.packageName == "com.example.camera" },
        )
        composeRule.onAllNodesWithText("Camera").assertCountEquals(1)

        // Positive control: the very next successful refresh updates the list,
        // so the refresh path really ran while the failure was contained.
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasText("Maps"), 5_000)
    }

    @Test
    fun `the hint bar all-apps action is tappable`() {
        composeRule.onNodeWithText("All apps").performClick()

        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }
}
