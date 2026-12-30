package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.settings.SettingsStore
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
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { launcher.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp(CAMERA, "Camera"),
            testApp(MAPS, "Google Maps"),
        )
        TestDoubles.packageSource.notifyChange()
        launcher.home.awaitUnassigned()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `zero renders as a space and matches consecutive words`() {
        launcher.allApps.open()

        // "google maps" on T9 with the space typed as 0.
        launcher.typeDigits("46645306277")

        launcher.allApps.awaitQuery("466453 6277")
        launcher.allApps.awaitApp("Google Maps")
    }

    @Test
    fun `OK assigns the focused app to slot 3`() {
        launcher.press(KeyEvent.KEYCODE_3)
        launcher.slotPicker.awaitSlot(3)
        launcher.slotPicker.assertNoOpenAction()

        launcher.press(KeyEvent.KEYCODE_DPAD_CENTER)
        launcher.home.awaitPinned(3, "Camera")

        assertEquals(CAMERA, onStore(pump) { settings.slots.first()[2] })
    }

    @Test
    fun `a query that matches nothing explains that Back erases a digit`() {
        launcher.allApps.open()

        launcher.typeDigits("52")

        // Neither label starts 5-2, so the screen explains the empty result:
        // the hint must name the erase, not promise that Back clears it all.
        launcher.allApps.awaitNoAppsMatch()
        launcher.allApps.assertClearSearchHintAbsent()
        launcher.allApps.awaitEraseDigitHint()

        // One Back drops only the last digit: the strip still holds "5", and
        // the hint that stays on screen still names the erase.
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.allApps.awaitQuery("5")
        launcher.allApps.assertQueryAbsent("52")
        launcher.allApps.awaitEraseDigitHint()
    }

    @Test
    fun `leaving all apps for good clears the query`() {
        launcher.allApps.open()
        launcher.typeDigits("52")
        launcher.allApps.awaitQuery("52")

        // Home resets navigation with the query still typed: this is a final
        // leave, not a Back erase.
        launcher.sendHomeIntent()
        launcher.home.awaitUnassigned()

        launcher.allApps.open()

        // The query is gone, so the strip shows its placeholder, not "52".
        launcher.allApps.awaitSearchPrompt()
        launcher.allApps.assertQueryAbsent("52")
    }

    @Test
    fun `a custom label moves the app to its sort position`() {
        onStore(pump) { settings.setLabel(MAPS, "Aerial") }
        launcher.allApps.open()

        // "Aerial" sorts before "Camera", so it owns the initial selection.
        launcher.allApps.awaitSelectedRow("Aerial")
        assertEquals("Aerial", onStore(pump) { settings.labels.first()[MAPS] })
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}
