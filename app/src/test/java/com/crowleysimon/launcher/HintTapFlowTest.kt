package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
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
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { launcher.waitForIdle() }

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp(CAMERA, "Camera"),
            testApp(MAPS, "Maps"),
        )
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitUnassigned()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `the all-apps actions hint opens app actions for the focused row`() {
        launcher.allApps.open()

        launcher.allApps.clickActionsHint()

        launcher.appActions.awaitOpen()
    }

    @Test
    fun `the settings change hint cycles hint bar style`() {
        launcher.settings.open()
        repeat(4) { launcher.press(KeyEvent.KEYCODE_DPAD_DOWN) }

        launcher.settings.clickChangeHint()

        launcher.settings.awaitHintBarStyle("Compact", substring = false)
    }

    @Test
    fun `the log clear hint asks before emptying the log`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 1L),
        )
        launcher.notificationLog.awaitBadge(1)

        launcher.press(KeyEvent.KEYCODE_0)
        launcher.notificationLog.awaitEntry("Ada")

        launcher.notificationLog.clickClearHint()

        launcher.notificationLog.awaitClearConfirm()
        assertTrue(onStore(pump) { TestDoubles.notificationLog.entries.first() }.isNotEmpty())
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}
