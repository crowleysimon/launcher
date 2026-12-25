package com.crowleysimon.launcher.testing.robots.role

import android.app.Activity
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.heldKeyEvents
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf

/** Real role requests, activity-result callbacks, and default-home navigation. */
class RealHomeRoleRobot(
    driver: LauncherAppRobot,
) : LauncherActivityRobot(driver) {
    fun awaitExplainer() = awaitText("Set as your home app")

    /** The next role intent, which must be started for a result from the activity. */
    fun awaitRoleRequest(): Intent {
        waitUntil(5_000) {
            shadowOf(driver.activity).peekNextStartedActivityForResult() != null ||
                shadowOf(application()).peekNextStartedActivity() != null
        }
        val request = shadowOf(driver.activity).peekNextStartedActivityForResult()
        assertNotNull("the role request must be launched from the activity", request)
        assertTrue(
            "the role request must be started for a result, not from the application",
            request!!.requestCode >= 0,
        )
        // The same launch is recorded at application level too; consume it so
        // the next application launch read is the fallback.
        shadowOf(application()).nextStartedActivity
        return shadowOf(driver.activity).nextStartedActivityForResult.intent
    }

    fun cancelRoleRequest(intent: Intent) {
        runOnUiThread {
            shadowOf(driver.activity).receiveResult(intent, Activity.RESULT_CANCELED, null)
        }
        waitForIdle()
    }

    fun clickNotNow() = clickText("Not now")

    fun assertExplainerHintsHidden() {
        withCompose {
            onNodeWithText("Later").assertDoesNotExist()
            onNodeWithText("Choose").assertDoesNotExist()
        }
    }

    /** Keeps dispatch and the finishing read in the original single UI-thread waypoint. */
    fun backAtRootAndReadFinishing(): Boolean = runOnUiThread {
        driver.activity.dispatchKey(KeyEvent.KEYCODE_BACK)
        driver.activity.isFinishing
    }

    /** A real hold: DOWN(0), DOWN(1..repeats), UP, with one idle per delivered event. */
    fun holdExplainerOk(repeats: Int) {
        for (event in heldKeyEvents(KeyEvent.KEYCODE_DPAD_CENTER, repeats = repeats)) {
            runOnUiThread { driver.activity.dispatchKeyEvent(event) }
            waitForIdle()
        }
    }
}

/** Live notification/role grants and the original background/resume lifecycle waypoints. */
class RealGrantsRobot(
    driver: LauncherAppRobot,
) : LauncherActivityRobot(driver) {
    fun awaitNotificationAccess() = awaitText("Notification access")

    fun clickGrant() = clickText("Grant")

    /** Moves the real activity through a background/resume cycle. */
    fun resumeFromBackground() {
        runOnUiThread {
            driver.withCompose {
                activityRule.scenario.moveToState(Lifecycle.State.STARTED)
                activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            }
        }
        waitForIdle()
    }
}

/** Navigation through the real IntentAppLauncher without replacing its intents or raw assertions. */
class RealLauncherRobot(
    driver: LauncherAppRobot,
) : LauncherActivityRobot(driver) {
    fun awaitHomeSetup() = awaitText("1. Assign")

    fun openAllApps() {
        dispatch(KeyEvent.KEYCODE_POUND)
        awaitText("Type digits to search")
    }

    /** `#`, then `*` on the focused row: Camera, unpinned. */
    fun openActions() {
        openAllApps()
        dispatch(KeyEvent.KEYCODE_STAR)
        awaitText("Assign to slot", substring = true)
    }

    fun confirmUninstall() {
        awaitText("Uninstall?")
        withCompose {
            onNode(hasText("Uninstall") and hasAnyAncestor(isDialog())).performClick()
        }
    }
}
