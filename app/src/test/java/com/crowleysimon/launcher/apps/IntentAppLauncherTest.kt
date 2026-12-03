package com.crowleysimon.launcher.apps

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class IntentAppLauncherTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val launcher = IntentAppLauncher(application)

    private fun app(packageName: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = packageName,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    @Test
    fun `a system intent starts in a new task without resetting the task`() {
        launcher.launchIntent(
            Intent(Intent.ACTION_DELETE, "package:com.a.app".toUri()),
        )

        val started = shadowOf(application).nextStartedActivity
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        // The uninstaller's internal launch inherits the flags; RESET_TASK_IF_NEEDED
        // made it cancel the uninstall flow on Android 17 (and possibly others).
        assertEquals(0, started.flags and Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    }

    @Test
    fun `launching a pinned app still resets its task`() {
        launcher.launch(app("com.a.notes"))

        val started = shadowOf(application).nextStartedActivity
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED != 0)
    }
}
