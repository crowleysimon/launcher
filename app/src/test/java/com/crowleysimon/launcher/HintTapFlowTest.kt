package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.HintTapFlowRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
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
 * FAM-11: every HintBar hint that has an action is tappable and runs the same
 * shared action as the key. Four screens shipped inert hints (Appendix D);
 * this drives the wired hints through the real activity.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class HintTapFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val hints = HintTapFlowRobot()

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
        hints.awaitText("1. Assign")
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

    private val pump = hints.pump

    private fun dispatch(keyCode: Int) = hints.dispatch(keyCode)

    private fun openAllApps() = hints.openAllApps()

    /** `#`, then `*` on the focused row: Camera, unpinned. */
    private fun openActions() = hints.openActions()

    @Test
    fun `the all-apps actions hint opens app actions for the focused row`() {
        openAllApps()

        hints.clickText("Actions")

        hints.awaitText("Assign to slot", substring = true)
    }

    @Test
    fun `the settings change hint cycles hint bar style`() {
        dispatch(KeyEvent.KEYCODE_STAR)
        hints.awaitText("Settings")
        repeat(4) { dispatch(KeyEvent.KEYCODE_DPAD_DOWN) }

        hints.clickText("Change")

        hints.awaitText("Compact")
    }

    @Test
    fun `the log clear hint asks before emptying the log`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
        )
        hints.awaitText("Filtered (1)")

        dispatch(KeyEvent.KEYCODE_0)
        hints.awaitText("Ada")

        hints.clickText("Clear")

        hints.awaitText("Clear notifications?")
        assertTrue(onStore(pump) { TestDoubles.notificationLog.entries.first() }.isNotEmpty())
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}
