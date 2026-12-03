package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.RealIconLoaderRule
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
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
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: com.crowleysimon.launcher.settings.SettingsStore

    private val pump = { composeRule.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app(CAMERA, "Camera"),
            app(GHOST, "Ghost"),
        )
        TestDoubles.packageSource.notifyChange()
        // The icon only renders on a filled tile: pin both to slot 1 and 2.
        com.crowleysimon.launcher.testing.onStore(pump) {
            settings.assignSlot(0, CAMERA)
            settings.assignSlot(1, GHOST)
        }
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
    fun `an installed app's icon is decoded and cached across a round trip`() {
        // The loader ran for the tiles, the decoded Camera has no monogram and
        // the icon-less Ghost keeps one.
        composeRule.waitUntil(5_000) { realIcons.lookupsByPackage[CAMERA] != null }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("C").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onAllNodesWithText("C").assertCountEquals(0)
        composeRule.waitUntilExactlyOneExists(hasText("G"), 5_000)

        val cameraLookups = realIcons.lookupsByPackage.getValue(CAMERA)

        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("1. Camera"), 5_000)
        composeRule.waitForIdle()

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
