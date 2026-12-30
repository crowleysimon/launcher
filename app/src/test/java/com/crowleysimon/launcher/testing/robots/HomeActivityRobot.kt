package com.crowleysimon.launcher.testing.robots

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.launcher.MainActivity
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.dispatchKeyEventPreIme
import com.crowleysimon.launcher.testing.dispatchKeyPreIme
import com.crowleysimon.launcher.testing.heldKeyEvents
import java.time.Duration
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Shadows.shadowOf

/** Thin real-`MainActivity` driver exposing the app's per-screen robots. */
class HomeActivityRobot : TestRule {
    internal val composeRule: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity> =
        createAndroidComposeRule<MainActivity>()

    val activity: MainActivity get() = composeRule.activity
    val lifecycleState: Lifecycle.State get() = composeRule.activity.lifecycle.currentState
    val isFinishing: Boolean get() = composeRule.activity.isFinishing

    val home = HomeScreenRobot(composeRule)
    val allApps = AllAppsScreenRobot(composeRule, ::press)
    val appActions = AppActionsScreenRobot(composeRule, ::press)
    val slotPicker = SlotPickerScreenRobot(composeRule)
    val rename = RenameScreenRobot(composeRule)
    val settings = SettingsScreenRobot(composeRule, ::press)
    val hiddenApps = HiddenAppsScreenRobot(composeRule)
    val defaultHome = DefaultHomeScreenRobot(composeRule)
    val notificationFilter = NotificationFilterScreenRobot(composeRule, ::press)
    val notificationLog = NotificationLogScreenRobot(composeRule)

    override fun apply(base: Statement, description: Description): Statement =
        composeRule.apply(base, description)

    /** Dispatches through `Activity.dispatchKeyEvent` and idles after the down/up pair. */
    fun press(keyCode: Int, repeatCount: Int = 0): Boolean {
        val consumed = pressRaw(keyCode, repeatCount)
        waitForIdle()
        return consumed
    }

    /** Raw `Activity.dispatchKeyEvent` without an added idle boundary. */
    fun pressRaw(keyCode: Int, repeatCount: Int = 0): Boolean {
        var consumed = false
        runOnUiThread { consumed = activity.dispatchKey(keyCode, repeatCount) }
        return consumed
    }

    fun pressAll(vararg keyCodes: Int) {
        keyCodes.forEach { press(it) }
    }

    fun typeDigits(digits: String) {
        digits.forEach { digit -> press(KeyEvent.KEYCODE_0 + (digit - '0')) }
    }

    /** Real held key sequence: DOWN(0), DOWN(1..repeats), UP, idling after every event. */
    fun hold(keyCode: Int, repeats: Int = 3) {
        for (event in heldKeyEvents(keyCode, repeats = repeats)) {
            runOnUiThread { activity.dispatchKeyEvent(event) }
            waitForIdle()
        }
    }

    /** Pre-IME key dispatch with no added idle boundary. */
    fun dispatchPreIme(keyCode: Int, repeatCount: Int = 0): Boolean {
        var consumed = false
        runOnUiThread { consumed = activity.dispatchKeyPreIme(keyCode, repeatCount) }
        return consumed
    }

    /** Delivers a pre-built event through the pre-IME path without added idling. */
    fun dispatchPreImeEvent(event: KeyEvent): Boolean {
        var consumed = false
        runOnUiThread { consumed = activity.dispatchKeyEventPreIme(event) }
        return consumed
    }

    /** One regular (non-pre-IME) Call DOWN/UP pair with shared uptime. */
    fun sendCallDownAndUp(): Pair<Boolean, Boolean> {
        val consumed = runOnUiThread {
            val downTime = SystemClock.uptimeMillis()
            val down = KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_CALL, 0)
            val up = KeyEvent(downTime, downTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_CALL, 0)
            activity.dispatchKeyEvent(down) to activity.dispatchKeyEvent(up)
        }
        waitForIdle()
        return consumed
    }

    fun sendHomeIntent() {
        runOnUiThread {
            activity.onNewIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        }
        waitForIdle()
    }

    fun pressBack() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }

    fun recreate() {
        composeRule.activityRule.scenario.recreate()
        waitForIdle()
    }

    fun backgroundAndResume() {
        runOnUiThread {
            composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        }
        waitForIdle()
    }

    fun advanceMainLooperBy(duration: Duration) {
        shadowOf(Looper.getMainLooper()).idleFor(duration)
        waitForIdle()
    }

    fun idleMainLooperAndCompose(turns: Int = 4) {
        repeat(turns) {
            shadowOf(Looper.getMainLooper()).idle()
            waitForIdle()
        }
    }

    fun settle(turns: Int = 10) {
        repeat(turns) {
            waitForIdle()
            Thread.sleep(25)
        }
    }

    fun notifyContentChange(uri: Uri) {
        runOnUiThread {
            activity.contentResolver.notifyChange(uri, null)
            shadowOf(Looper.getMainLooper()).idle()
        }
        waitForIdle()
    }

    fun activityInfoFlags(): Int = activity.packageManager.getActivityInfo(
        activity.componentName,
        0,
    ).flags

    fun <T> onActivity(action: (MainActivity) -> T): T {
        var result: T? = null
        composeRule.activityRule.scenario.onActivity { result = action(it) }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    fun <T> runOnUiThread(action: () -> T): T = composeRule.runOnUiThread(action)
    fun <T> runOnIdle(action: () -> T): T = composeRule.runOnIdle(action)
    fun waitForIdle() = composeRule.waitForIdle()
    fun waitUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) =
        composeRule.waitUntil(timeoutMillis, condition)

    fun awaitAppLaunch(timeoutMillis: Long = 5_000) {
        waitUntil(timeoutMillis) { TestDoubles.appLauncher.launched.isNotEmpty() }
    }

    fun awaitLaunchCount(count: Int, timeoutMillis: Long = 5_000) {
        waitUntil(timeoutMillis) { TestDoubles.appLauncher.launched.size == count }
    }

    private fun application(): Application = ApplicationProvider.getApplicationContext()

    fun awaitStartedIntent(timeoutMillis: Long = 5_000): Intent {
        waitUntil(timeoutMillis) { shadowOf(application()).peekNextStartedActivity() != null }
        return shadowOf(application()).nextStartedActivity
    }

    fun awaitStartedIntents(timeoutMillis: Long = 5_000): List<Intent> {
        waitUntil(timeoutMillis) { shadowOf(application()).peekNextStartedActivity() != null }
        return generateSequence { shadowOf(application()).nextStartedActivity }.toList()
    }

    fun awaitRoleRequest(timeoutMillis: Long = 5_000): Intent {
        waitUntil(timeoutMillis) {
            shadowOf(activity).peekNextStartedActivityForResult() != null ||
                shadowOf(application()).peekNextStartedActivity() != null
        }
        val request = shadowOf(activity).peekNextStartedActivityForResult()
        assertNotNull("the role request must be launched from the activity", request)
        assertTrue(
            "the role request must be started for a result, not from the application",
            request!!.requestCode >= 0,
        )
        // Consume the duplicate application-level record so the next read is the fallback.
        shadowOf(application()).nextStartedActivity
        return shadowOf(activity).nextStartedActivityForResult.intent
    }

    fun cancelRoleRequest(intent: Intent) {
        runOnUiThread {
            shadowOf(activity).receiveResult(intent, Activity.RESULT_CANCELED, null)
        }
        waitForIdle()
    }
}

/** Shared `AppEntry` factory without hardcoded fixture identities. */
fun testApp(
    packageName: String,
    label: String,
    isSystem: Boolean = false,
) = AppEntry(
    packageName = packageName,
    activityName = "$packageName.Main",
    label = label,
    versionCode = 1L,
    isSystem = isSystem,
    launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
)
