package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.RealIconLoaderRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * HOME-18: the icon pipeline over the **real** `PackageIconLoader` and
 * PackageManager. Tier 2 covered decode/cache, tier 3 the monogram; this drives
 * both through the activity and observes the monogram (a "C" text) versus a
 * decoded icon, plus the cache across a navigation round-trip.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class IconPipelineFlowTest {

    @get:Rule(order = 0)
    val realIcons = RealIconLoaderRule(iconPackages = listOf(CAMERA))

    @get:Rule(order = 1)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 2)
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { launcher.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp(CAMERA, "Camera"),
            testApp(GHOST, "Ghost"),
        )
        TestDoubles.packageSource.notifyChange()
        // The icon only renders on a filled tile: pin both to slot 1 and 2.
        onStore(pump) {
            settings.assignSlot(0, CAMERA)
            settings.assignSlot(1, GHOST)
        }
        launcher.home.awaitPinned(1, "Camera")
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `an installed app's icon is decoded and cached across a round trip`() {
        // The loader ran for the tiles, the decoded Camera has no monogram and
        // the icon-less Ghost keeps one.
        launcher.waitUntil(5_000) { realIcons.lookupsByPackage[CAMERA] != null }
        launcher.home.awaitMonogramAbsent("C")
        launcher.home.awaitMonogram("G")

        val cameraLookups = realIcons.lookupsByPackage.getValue(CAMERA)

        launcher.allApps.open()
        launcher.press(KeyEvent.KEYCODE_BACK)
        launcher.home.awaitPinned(1, "Camera")
        launcher.waitForIdle()

        assertEquals(
            "the decoded icon must be cached per package+version (nulls are retried by design)",
            cameraLookups,
            realIcons.lookupsByPackage.getValue(CAMERA),
        )
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val GHOST = "com.example.ghost"
    }
}
