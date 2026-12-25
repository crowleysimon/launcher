package com.crowleysimon.launcher.testing.robots.role

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import org.robolectric.Shadows.shadowOf

/** Compose and raw-intent mechanics shared by the real MainActivity flow robots. */
abstract class LauncherActivityRobot(
    driver: LauncherAppRobot,
) : ScreenRobot<LauncherAppRobot>(driver) {
    /** The original activity dispatch followed by its explicit Compose idle boundary. */
    fun dispatch(keyCode: Int) {
        driver.dispatchHardware(keyCode)
        waitForIdle()
    }

    fun awaitText(text: String, substring: Boolean = false) {
        withCompose { waitUntilExactlyOneExists(hasText(text, substring = substring), 5_000) }
    }

    fun awaitTag(tag: String) {
        withCompose { waitUntilExactlyOneExists(hasTestTag(tag), 5_000) }
    }

    fun awaitGrid() = awaitTag("tile-0")

    fun awaitDefaultHomeSettings() = awaitText("Default home", substring = true)

    fun clickText(text: String) {
        withCompose { onNodeWithText(text).performClick() }
    }

    protected fun application(): Application = ApplicationProvider.getApplicationContext()

    /** Pops the intent the production launcher started from the application. */
    fun awaitStartedIntent(): Intent {
        waitUntil(5_000) { shadowOf(application()).peekNextStartedActivity() != null }
        return shadowOf(application()).nextStartedActivity
    }

    /** Drains all launches after the first one arrives, preserving the shadow's raw order. */
    fun awaitStartedIntents(): List<Intent> {
        waitUntil(5_000) { shadowOf(application()).peekNextStartedActivity() != null }
        return generateSequence { shadowOf(application()).nextStartedActivity }.toList()
    }
}
