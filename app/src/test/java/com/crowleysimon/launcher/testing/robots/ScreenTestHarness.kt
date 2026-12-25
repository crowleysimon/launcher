package com.crowleysimon.launcher.testing.robots

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.launcher.MainActivity
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.dispatchKeyEventPreIme
import com.crowleysimon.launcher.testing.dispatchKeyPreIme
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Owns Compose mechanics; domain fixtures, timing, and behavioral assertions stay in each screen's robot. */
open class ComposeRobot<R : ComposeTestRule>(protected val composeRule: R) : TestRule {
    final override fun apply(base: Statement, description: Description): Statement = composeRule.apply(base, description)

    fun setContent(content: @Composable () -> Unit) {
        check(composeRule is ComposeContentTestRule) { "This activity supplies its own content" }
        composeRule.setContent(content)
    }

    /** Exact Compose operations in domain robots, never directly in the test classes. */
    fun <T> withCompose(action: R.() -> T): T = composeRule.action()
    fun <T> runOnIdle(action: () -> T): T = composeRule.runOnIdle(action)
    fun <T> runOnUiThread(action: () -> T): T = composeRule.runOnUiThread(action)
    fun waitForIdle() = composeRule.waitForIdle()
    fun waitUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) = composeRule.waitUntil(timeoutMillis, condition)
}

/** The original isolated-screen rule and its immediate test-dispatcher behavior. */
@Suppress("DEPRECATION")
open class ScreenTestHarness : ComposeRobot<ComposeContentTestRule>(
    androidx.compose.ui.test.junit4.createComposeRule(),
)

/** The real activity host used by the original layer-four Hilt flows. */
open class LauncherAppRobot : ComposeRobot<
    androidx.compose.ui.test.junit4.AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>
>(createAndroidComposeRule<MainActivity>()) {
    val activity: MainActivity get() = composeRule.activity

    /** The exact raw dispatch method; the caller retains the original explicit idle boundary, if any. */
    fun dispatchHardware(keyCode: Int, repeatCount: Int = 0): Boolean {
        var consumed = false
        runOnUiThread { consumed = activity.dispatchKey(keyCode, repeatCount) }
        return consumed
    }

    /** Same pre-IME delivery as the hardware text-entry tests; never substituted with Compose performTextInput. */
    fun dispatchPreIme(keyCode: Int, repeatCount: Int = 0): Boolean {
        var consumed = false
        runOnUiThread { consumed = activity.dispatchKeyPreIme(keyCode, repeatCount) }
        return consumed
    }

    /** Delivers one pre-existing event through the original pre-IME path. */
    fun dispatchPreImeEvent(event: KeyEvent): Boolean {
        var consumed = false
        runOnUiThread { consumed = activity.dispatchKeyEventPreIme(event) }
        return consumed
    }

    fun recreateActivity() = composeRule.activityRule.scenario.recreate()
    fun <T> onActivity(action: (MainActivity) -> T): T {
        var result: T? = null
        composeRule.activityRule.scenario.onActivity { result = action(it) }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }
}

abstract class ScreenRobot<I : ComposeRobot<*>>(protected val driver: I) {
    fun <T> withCompose(action: ComposeTestRule.() -> T): T = driver.withCompose { this.action() }
    fun <T> runOnIdle(action: () -> T): T = driver.runOnIdle(action)
    fun <T> runOnUiThread(action: () -> T): T = driver.runOnUiThread(action)
    fun waitForIdle() = driver.waitForIdle()
    fun waitUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) = driver.waitUntil(timeoutMillis, condition)
}
