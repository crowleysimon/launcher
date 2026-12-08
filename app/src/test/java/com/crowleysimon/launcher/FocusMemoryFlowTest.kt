package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.onStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FAM-10: every pushed screen restores its previously focused row when
 * revisited, through the real activity and the per-screen saveable state
 * holder. Previously only All apps proved it.
 *
 * The selection is observed through `FocusableRow`'s new `Selected` semantics
 * (mirroring the Settings/Weather sibling); the mutation proof breaks that
 * observable and turns every test here red.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class FocusMemoryFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app(CAMERA, "Camera"),
            app(MAPS, "Maps"),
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

    private val pump = { composeRule.waitForIdle() }

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    private fun openSettings() {
        dispatch(KeyEvent.KEYCODE_STAR)
        // The Settings header title is destination-unique and always visible
        // regardless of which row focus memory restores.
        composeRule.waitUntilExactlyOneExists(hasText("Settings"), 5_000)
    }

    private fun openFilterFromSettings() {
        openSettings()
        // Row 3 is Notification filter; the digit opens it without depending on
        // where the restored selection sits.
        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Notification access"), 5_000)
    }

    @Test
    fun `the home grid restores its focused tile after a detour`() {
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("tile-6").assertIsSelected()

        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

        // Home was pushed off the tree and came back: the saveable focus index,
        // not the initial one, owns the highlight.
        composeRule.onNodeWithTag("tile-6").assertIsSelected()
    }

    @Test
    fun `settings restores its focused row on revisit`() {
        openSettings()

        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithText("3 Notification filter", substring = true).assertIsSelected()

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

        openSettings()

        composeRule.onNodeWithText("3 Notification filter", substring = true).assertIsSelected()
    }

    @Test
    fun `app actions restores its focused row on revisit`() {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithText("3 Hide", substring = true).assertIsSelected()

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        dispatch(KeyEvent.KEYCODE_STAR)
        // On re-entry the list is scrolled to the restored row, so the wait is
        // for that row, not for the first one.
        composeRule.waitUntilExactlyOneExists(hasText("3 Hide", substring = true), 5_000)

        composeRule.onNodeWithText("3 Hide", substring = true).assertIsSelected()
    }

    @Test
    fun `hidden apps restores its focused row on revisit`() {
        onStore(pump) {
            settings.hide(CAMERA)
            settings.hide(MAPS)
        }

        openSettings()
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Hidden apps"), 5_000)

        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.waitUntilExactlyOneExists(hasText("Maps") and isSelected(), 10_000)

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("2 Hidden apps"), 5_000)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Hidden apps"), 5_000)

        composeRule.waitUntilExactlyOneExists(hasText("Maps") and isSelected(), 10_000)
    }

    @Test
    fun `the notification filter restores its focused row on revisit`() {
        openFilterFromSettings()

        // Access row, then Camera, then Maps.
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithText("Maps").assertIsSelected()

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("3 Notification filter", substring = true), 5_000)

        openFilterFromSettings()

        composeRule.onNodeWithText("Maps").assertIsSelected()
    }

    @Test
    fun `the notification log restores its focused row on revisit`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
            FilteredNotification("k2", MAPS, "Bo", "Standup?", 2L),
        )
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (2)"), 5_000)

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithText("Standup?").assertIsSelected()

        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)

        composeRule.onNodeWithText("Standup?").assertIsSelected()
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}
