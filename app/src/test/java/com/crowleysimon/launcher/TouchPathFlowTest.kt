package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FAM-15: touch is a second input path. Integration previously clicked only
 * hints and dialog buttons; these are the row and tile taps through the real
 * activity, each matching what OK does on the same target.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class TouchPathFlowTest {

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
    fun `tapping a filled home tile launches it`() {
        onStore(pump) { settings.assignSlot(0, CAMERA) }
        composeRule.waitUntilExactlyOneExists(hasText("1. Camera"), 5_000)

        composeRule.onNodeWithTag("tile-0").performClick()

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(CAMERA, TestDoubles.appLauncher.launched.single().component?.packageName)
    }

    @Test
    fun `tapping an all-apps row launches it`() {
        openAllApps()

        composeRule.onNodeWithText("Camera").performClick()

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(CAMERA, TestDoubles.appLauncher.launched.single().component?.packageName)
    }

    @Test
    fun `tapping a settings row opens it`() {
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Settings"), 5_000)

        composeRule.onNodeWithText("2 Hidden apps").performClick()

        composeRule.waitUntilExactlyOneExists(hasText("Hidden apps"), 5_000)
    }

    @Test
    fun `tapping a slot-picker row assigns the app there`() {
        openAllApps()
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Assign to slot", substring = true), 5_000)
        dispatch(KeyEvent.KEYCODE_1)
        composeRule.waitUntilExactlyOneExists(hasText("2 Empty"), 5_000)

        composeRule.onNodeWithText("2 Empty").performClick()

        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        assertEquals(CAMERA, onStore(pump) { settings.slots.first()[1] })
    }

    @Test
    fun `tapping a hidden row unhides the app`() {
        onStore(pump) { settings.hide(CAMERA) }

        dispatch(KeyEvent.KEYCODE_STAR)
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Hidden apps"), 5_000)

        composeRule.onNodeWithText("Camera").performClick()

        composeRule.waitUntilExactlyOneExists(hasText("No hidden apps"), 5_000)
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })
    }

    @Test
    fun `tapping a log row opens it and removes the entry`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
        )
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (1)"), 5_000)

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)

        composeRule.onNodeWithText("Ada").performClick()

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(CAMERA, TestDoubles.appLauncher.launched.single().component?.packageName)
        composeRule.waitUntilExactlyOneExists(hasText("No filtered notifications"), 5_000)
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}
