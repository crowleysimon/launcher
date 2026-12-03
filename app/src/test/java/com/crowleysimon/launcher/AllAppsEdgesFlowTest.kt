package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.onStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The All apps edges that only lived at tier 2/3: `0` as a separator, the
 * no-match state, the query reset on a final leave and the custom-label sort
 * position, all through the real activity.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class AllAppsEdgesFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app(CAMERA, "Camera"),
            app(MAPS, "Google Maps"),
        )
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasText("1. Assign"), 5_000)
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

    private val pump = { composeRule.waitForIdle() }

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    private fun openAllApps() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }

    @Test
    fun `zero renders as a space and matches consecutive words`() {
        openAllApps()

        // "google maps" on T9 with the space typed as 0.
        for (digit in "46645306277") dispatch(KeyEvent.KEYCODE_0 + (digit - '0'))

        composeRule.waitUntilExactlyOneExists(hasText("466453 6277"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Google Maps"), 5_000)
    }

    @Test
    fun `OK assigns the focused app to slot 3`() {
        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Slot 3 · Choose an app"), 5_000)
        composeRule.onAllNodesWithText("Open").assertCountEquals(0)

        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("3. Camera"), 5_000)

        assertEquals(CAMERA, onStore(pump) { settings.slots.first()[2] })
    }

    @Test
    fun `a query that matches nothing explains that Back erases a digit`() {
        openAllApps()

        dispatch(KeyEvent.KEYCODE_5)
        dispatch(KeyEvent.KEYCODE_2)

        // Neither label starts 5-2, so the screen explains the empty result:
        // the hint must name the erase, not promise that Back clears it all.
        composeRule.waitUntilExactlyOneExists(hasText("No apps match"), 5_000)
        composeRule.onAllNodesWithText("Press Back to clear the search").assertCountEquals(0)
        composeRule.waitUntilExactlyOneExists(hasText("Press Back to erase a digit"), 5_000)

        // One Back drops only the last digit: the strip still holds "5", and
        // the hint that stays on screen still names the erase.
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("5"), 5_000)
        composeRule.onAllNodesWithText("52").assertCountEquals(0)
        composeRule.waitUntilExactlyOneExists(hasText("Press Back to erase a digit"), 5_000)
    }

    @Test
    fun `leaving all apps for good clears the query`() {
        openAllApps()
        dispatch(KeyEvent.KEYCODE_5)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("52"), 5_000)

        // Home resets navigation with the query still typed: this is a final
        // leave, not a Back erase.
        composeRule.runOnUiThread {
            composeRule.activity.onNewIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            )
        }
        composeRule.waitForIdle()
        composeRule.waitUntilExactlyOneExists(hasText("1. Assign"), 5_000)

        openAllApps()

        // The query is gone, so the strip shows its placeholder, not "52".
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        composeRule.onAllNodesWithText("52").assertCountEquals(0)
    }

    @Test
    fun `a custom label moves the app to its sort position`() {
        onStore(pump) { settings.setLabel(MAPS, "Aerial") }
        openAllApps()

        // "Aerial" sorts before "Camera", so it owns the initial selection.
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Aerial") and isSelected())
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("Aerial", onStore(pump) { settings.labels.first()[MAPS] })
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}
