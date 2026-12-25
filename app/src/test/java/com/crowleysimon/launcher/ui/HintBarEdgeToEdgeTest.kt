package com.crowleysimon.launcher.ui

import android.content.Intent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.HintBarEdgeToEdgeRobot
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Edge-to-edge defect: the hint bar's rounded box sat above the navigation-bar
 * inset and the wallpaper showed through the strip below it. The root now
 * leaves the bottom inset to the hint bar, whose background owns it, so its
 * colour reaches the bottom of the screen.
 *
 * Falsified by padding the root's bottom again (or dropping the bar's inset
 * padding): the bottom row then renders the screen background and the colour
 * comparison fails.
 *
 * Harness (b): every `Screen` route resolves its ViewModel with
 * `hiltViewModel()`, so the real root cannot be constructed on a plain
 * compose rule; this uses the app's existing Hilt activity harness and
 * dispatches a 96 px navigation-bar inset onto the decor view. Robolectric
 * windows have no system bars, and the assertion samples the real rendering,
 * so it needs native graphics.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class HintBarEdgeToEdgeTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = LauncherAppRobot()

    private val hintBar = HintBarEdgeToEdgeRobot(composeRule)
    private val navBarPx = 96

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            AppEntry(
                packageName = CAMERA,
                activityName = "$CAMERA.Main",
                label = "Camera",
                versionCode = 1L,
                isSystem = false,
                launchIntent = Intent().setClassName(CAMERA, "$CAMERA.Main"),
            ),
        )
        TestDoubles.packageSource.notifyChange()
        hintBar.awaitHintBar()
        hintBar.injectNavigationBarInset(navBarPx)
        hintBar.assertInsetLanded(navBarPx)
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    @Test
    fun `the hint bar background reaches the bottom of the screen`() {
        hintBar.assertBackgroundReachesBottom(navBarPx)
    }

    private companion object {
        const val CAMERA = "com.example.camera"
    }
}
