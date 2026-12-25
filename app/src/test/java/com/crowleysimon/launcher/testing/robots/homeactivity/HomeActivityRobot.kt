package com.crowleysimon.launcher.testing.robots.homeactivity

import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import androidx.lifecycle.Lifecycle
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import java.time.Duration
import org.robolectric.Shadows.shadowOf

/** Shared activity operations and the screen robots available in a real-launcher flow. */
class HomeActivityRobot(driver: LauncherAppRobot) : LauncherScreenRobot(driver) {
    val home = HomeScreenRobot(driver)
    val allApps = AllAppsScreenRobot(driver)
    val appActions = AppActionsScreenRobot(driver)
    val slotPicker = SlotPickerScreenRobot(driver)
    val settings = SettingsScreenRobot(driver)
    val hiddenApps = HiddenAppsScreenRobot(driver)
    val notificationFilter = NotificationFilterScreenRobot(driver)
    val notificationLog = NotificationLogScreenRobot(driver)
    val store = LauncherSettingsStoreRobot(driver)

    fun givenApps(vararg entries: AppEntry) {
        TestDoubles.packageSource.entries = entries.toList()
        TestDoubles.packageSource.notifyChange()
    }

    /** Dispatches through Activity.dispatchKeyEvent and idles after every down/up pair. */
    fun press(keyCode: Int): Boolean = dispatch(keyCode)

    fun pressAll(vararg keyCodes: Int) {
        keyCodes.forEach(::press)
    }

    fun typeDigits(digits: String) {
        digits.forEach { digit -> press(KeyEvent.KEYCODE_0 + (digit - '0')) }
    }

    fun sendHomeIntent() {
        runOnUiThread {
            driver.activity.onNewIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            )
        }
        waitForIdle()
    }

    fun recreate() {
        driver.recreateActivity()
        waitForIdle()
    }

    fun backgroundAndResume() {
        driver.withCompose {
            runOnUiThread {
                activityRule.scenario.moveToState(Lifecycle.State.STARTED)
                activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            }
        }
        waitForIdle()
    }

    fun advanceMainLooperBy(duration: Duration) {
        shadowOf(Looper.getMainLooper()).idleFor(duration)
        waitForIdle()
    }

    fun settleForNegativeAssertion() {
        repeat(10) {
            waitForIdle()
            Thread.sleep(25)
        }
    }

    fun isFinishing(): Boolean = driver.activity.isFinishing

    fun activityInfoFlags(): Int = driver.activity.packageManager.getActivityInfo(
        driver.activity.componentName,
        0,
    ).flags
}

open class LauncherScreenRobot(driver: LauncherAppRobot) : ScreenRobot<LauncherAppRobot>(driver) {
    /** Keeps the raw consumption result available without changing the original dispatch path. */
    protected fun dispatch(keyCode: Int): Boolean {
        val consumed = driver.dispatchHardware(keyCode)
        waitForIdle()
        return consumed
    }
}

/** The common fixture used by these activity flows, without changing its intent identity. */
fun testApp(packageName: String, label: String) = AppEntry(
    packageName = packageName,
    activityName = "$packageName.Main",
    label = label,
    versionCode = 1L,
    isSystem = false,
    launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
)
