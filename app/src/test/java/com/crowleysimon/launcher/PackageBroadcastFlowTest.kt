package com.crowleysimon.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.testing.RealPackageSourceRule
import com.crowleysimon.launcher.testing.dispatchKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Layer 5 for the catalogue: the manifest `PackageChangeReceiver`, driven by a
 * real system broadcast, over the real `PackageManagerSource`.
 *
 * Every other catalogue test pokes `FakePackageSource` and calls
 * `notifyChange()`, which skips the two halves that exist only in production: the
 * receiver the platform actually instantiates, and the real
 * `queryIntentActivities` behind the refresh. Here the receiver is reached by
 * `Context.sendBroadcast` (Robolectric registers the manifest receiver and
 * dispatches to it), the query is a real one over packages installed in the
 * shadow `PackageManager`, and the assertion is on the all-apps list the user
 * reads.
 *
 * Not covered, and why: the *removal* path. `ShadowApplicationPackageManager`
 * leaves the manifest query in a state that throws once a package is removed
 * mid-test, so an uninstall cannot be driven this way — `CatalogueRefreshFlowTest`
 * covers that one through the real repository with a driven source.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class PackageBroadcastFlowTest {

    @get:Rule(order = 0)
    val sourceRule = RealPackageSourceRule()

    @get:Rule(order = 1)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    /** A complete activity the real `PackageManager` will answer a MAIN/LAUNCHER query for. */
    private fun install(packageName: String) {
        val activity = ActivityInfo().apply {
            this.packageName = packageName
            name = "$packageName.Main"
            applicationInfo = ApplicationInfo().apply { this.packageName = packageName }
            // Explicit activity-specific label, including application metadata required by
            // ResolveInfo.loadLabel; the production mapper never substitutes a package-only entry.
            nonLocalizedLabel = packageName
        }
        shadowOf(context().packageManager).addResolveInfoForIntent(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            ResolveInfo().apply { activityInfo = activity },
        )
    }

    private fun sendBroadcast(action: String) {
        context().sendBroadcast(Intent(action))
        composeRule.waitForIdle()
    }

    private fun openAllApps() {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_POUND) }
        composeRule.waitForIdle()
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        // The launcher is always in the shadow PackageManager (it is the app under
        // test) and the real source filters its own package out, so an empty
        // catalogue at the start is the honest baseline.
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_POUND) }
        composeRule.waitForIdle()
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        composeRule.onAllNodesWithText(context().packageName).assertCountEquals(0)
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_BACK) }
        composeRule.waitForIdle()
    }

    @Test
    fun `a package-added broadcast puts the new app in the all-apps list`() {
        install(CAMERA)

        sendBroadcast(Intent.ACTION_PACKAGE_ADDED)

        openAllApps()
        // The explicit activity label is read through the real ResolveInfo.loadLabel,
        // preserving the new activity-specific (rather than application-global) labels.
        composeRule.waitUntilExactlyOneExists(hasText(CAMERA), 5_000)
    }

    @Test
    fun `a locale broadcast re-reads the catalogue without any package event`() {
        // The second intent-filter on the manifest receiver: a language change must
        // re-sort and re-label without a package broadcast anywhere.
        install(MAPS)

        sendBroadcast(Intent.ACTION_LOCALE_CHANGED)

        openAllApps()
        composeRule.waitUntilExactlyOneExists(hasText(MAPS), 5_000)
    }

    @Test
    fun `a broadcast the receiver does not handle leaves the catalogue alone`() {
        install(CAMERA)
        sendBroadcast(Intent.ACTION_PACKAGE_ADDED)
        openAllApps()
        composeRule.waitUntilExactlyOneExists(hasText(CAMERA), 5_000)
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_BACK) }
        composeRule.waitForIdle()

        // A second app, installed but announced with an action the receiver's
        // `when` does not list: the list must not pick it up.
        install(MAPS)
        sendBroadcast(Intent.ACTION_BATTERY_LOW)

        openAllApps()
        // Give the refresh a fair chance to arrive before claiming it did not.
        repeat(20) {
            composeRule.waitForIdle()
            Thread.sleep(25)
        }
        composeRule.onAllNodesWithText(MAPS).assertCountEquals(0)
        composeRule.waitUntilExactlyOneExists(hasText(CAMERA), 5_000)

        // Positive control: the SAME installed package IS picked up once the
        // receiver gets an action it does handle — a locale change, a different
        // branch of the receiver from the CAMERA install above — so the absence
        // above is the action being unhandled, not a dead refresh.
        sendBroadcast(Intent.ACTION_LOCALE_CHANGED)
        composeRule.waitUntilExactlyOneExists(hasText(MAPS), 5_000)
    }

    @Test
    fun `the launcher's own package is never offered as an app`() {
        // The real `PackageManager` *does* answer with the launcher itself (it is
        // the app under test, and it has a MAIN/LAUNCHER activity); the filter that
        // drops it lives in the production query, so this is the only place that
        // line of `PackageManagerSource` runs end to end.
        assertEquals(
            "the premise: the platform really does list the launcher",
            1,
            context().packageManager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                0,
            ).count { it.activityInfo.packageName == context().packageName },
        )

        sendBroadcast(Intent.ACTION_LOCALE_CHANGED)

        openAllApps()
        composeRule.onAllNodesWithText(context().packageName).assertCountEquals(0)
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}
