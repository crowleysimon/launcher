package com.crowleysimon.launcher.ui

import android.content.Intent
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.crowleysimon.launcher.MainActivity
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.TestDoubles
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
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
    val composeRule = createAndroidComposeRule<MainActivity>()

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
        composeRule.waitUntilExactlyOneExists(hasText("1. Assign"), 5_000)
        injectNavigationBarInset()
        assertInsetLanded()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    /**
     * The inset is dispatched onto the decor view because the override
     * composable cannot wrap the real activity's content. Its landing is
     * verified by the geometry it forces: the last hint sits at least the
     * injected inset above the root bottom whether the root pads it (old
     * behaviour) or the bar's own padding does (new).
     */
    private fun injectNavigationBarInset() {
        composeRule.runOnUiThread {
            val decor = composeRule.activity.window.decorView
            val current = ViewCompat.getRootWindowInsets(decor)
            val builder = if (current != null) {
                WindowInsetsCompat.Builder(current)
            } else {
                WindowInsetsCompat.Builder()
            }
            val insets = builder
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navBarPx))
                .build()
            ViewCompat.dispatchApplyWindowInsets(decor, insets)
        }
        composeRule.waitForIdle()
    }

    private fun assertInsetLanded() {
        val density = composeRule.activity.resources.displayMetrics.density
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val lastHint = composeRule.onNodeWithText("Dialer").getUnclippedBoundsInRoot()
        val gapPx = (root.bottom - lastHint.bottom).value * density
        assertTrue(
            "the injected navigation-bar inset must land: the last hint sits " +
                "${"%.0f".format(gapPx)}px above the root bottom, expected at least ${navBarPx}px",
            gapPx >= navBarPx,
        )
    }

    @Test
    fun `the hint bar background reaches the bottom of the screen`() {
        val pixels = composeRule.onRoot().captureToImage().toPixelMap()
        val centre = pixels.width / 2
        val bottom = pixels[centre, pixels.height - 2]
        // Inset above the bottom edge: inside the hint bar whether or not the
        // bar covers the navigation-bar strip (its text sits above it either
        // way), so this is the bar's own colour.
        val insideTheHintBar = pixels[centre, pixels.height - navBarPx - 2]
        val screenBackground = pixels[pixels.width - 2, 2]

        assertNotEquals(
            "the screen background must be visible somewhere other than the bar",
            screenBackground,
            insideTheHintBar,
        )
        assertEquals(
            "the hint bar's colour must extend down to the bottom of the screen",
            insideTheHintBar,
            bottom,
        )
    }

    private companion object {
        const val CAMERA = "com.example.camera"
    }
}
