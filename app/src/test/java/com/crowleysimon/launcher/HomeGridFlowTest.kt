package com.crowleysimon.launcher

import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.onStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The home grid's own edges, none of which the keypad suites reach.
 *
 * `KeyPadFlowTest` is about keys; this is about everything else that can move
 * the launcher: Back at the root, a touch long-press on a tile, and the two
 * failure messages — a pin that will not launch and a phone with no dialer.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class HomeGridFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { composeRule.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.example.camera", "Camera"),
            app("com.example.maps", "Maps"),
        )
        TestDoubles.packageSource.notifyChange()
        onStore(pump) { settings.assignSlot(0, "com.example.camera") }
        composeRule.waitUntilExactlyOneExists(hasText("1. Camera"), 5_000)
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
    fun `back at the root leaves the launcher open while it is the home app`() {
        dispatch(KeyEvent.KEYCODE_BACK)

        // The product rule: pressing Home already leaves the launcher, so Back on
        // the grid must not close it out from under the user.
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        assertFalse(
            "Back at the root must not finish the home app",
            composeRule.activity.isFinishing,
        )
    }

    @Test
    fun `a pin that will not launch says so on the grid`() {
        TestDoubles.appLauncher.succeed = false

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        composeRule.waitUntilExactlyOneExists(hasText("Couldn't open Camera"), 5_000)
        // The grid is still usable behind the message.
        composeRule.onNodeWithTag("tile-0").assertExists()
    }

    @Test
    fun `a launch error clears itself after a couple of seconds`() {
        TestDoubles.appLauncher.succeed = false

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Couldn't open Camera"), 5_000)

        // The message is transient: advance the main looper past the 2.5s delay
        // and it must be gone (and the grid usable again).
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Couldn't open Camera").assertCountEquals(0)
        composeRule.onNodeWithTag("tile-0").assertExists()
    }

    @Test
    fun `a phone with no dialer says so when Call is pressed`() {
        TestDoubles.appLauncher.failActions = setOf(Intent.ACTION_DIAL)

        dispatch(KeyEvent.KEYCODE_CALL)

        composeRule.waitUntilExactlyOneExists(hasText("Couldn't open the dialer"), 5_000)
        assertTrue("nothing may be launched", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `the dialer hint opens the dialer`() {
        // The hint bar is a touch surface as well as a legend, and "Call Dialer" is
        // the one hint with an action that is not reachable another way here.
        composeRule.onAllNodesWithText("Call").assertCountEquals(1)
        composeRule.onNodeWithText("Dialer").performClick()

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(Intent.ACTION_DIAL, TestDoubles.appLauncher.launched.single().action)
    }

    @Test
    fun `long-pressing a tile opens that app's actions`() {
        // The only path to the per-app menu that is not the keypad: a touch
        // long-press, which no key test can reach.
        composeRule.onNodeWithTag("tile-0").performTouchInput { longClick() }

        // Camera is pinned to slot 1, so its first row is the unpin action — the
        // menu is provably about the tile that was pressed. The row node merges its
        // number and its label, hence the substring.
        composeRule.waitUntilExactlyOneExists(hasText("Remove from slot 1", substring = true), 5_000)
        // The long press is not also a tap.
        assertTrue("a long press must not launch the app", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `long-pressing an empty tile does nothing`() {
        // Positive control: a long-press on a FILLED tile does open its actions,
        // so the empty-tile absence below is "nothing to act on" rather than a
        // dead long-press that would pass this test whatever the code did.
        composeRule.onNodeWithTag("tile-0").performTouchInput { longClick() }
        composeRule.waitUntilExactlyOneExists(hasText("Remove from slot 1", substring = true), 5_000)
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

        // There is no app to act on, so there is no menu; the press must not fall
        // through into the assign flow either.
        composeRule.onNodeWithTag("tile-1").performTouchInput { longClick() }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Slot 2 · Choose an app").assertCountEquals(0)
        composeRule.onAllNodesWithText("Assign to slot").assertCountEquals(0)
    }
}
