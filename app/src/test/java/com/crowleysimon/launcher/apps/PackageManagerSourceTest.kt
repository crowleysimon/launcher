package com.crowleysimon.launcher.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PackageManagerSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `maps a launchable activity to an entry`() = runTest {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        shadowOf(context.packageManager).addResolveInfoForIntent(
            launchIntent,
            ResolveInfo().apply {
                activityInfo = ActivityInfo().apply {
                    packageName = "com.example.other"
                    name = "com.example.other.MainActivity"
                    applicationInfo = ApplicationInfo().apply {
                        packageName = "com.example.other"
                        nonLocalizedLabel = "Other"
                        flags = ApplicationInfo.FLAG_SYSTEM
                    }
                }
            },
        )

        val entries = PackageManagerSource(context, UnconfinedTestDispatcher()).query()

        assertEquals(1, entries.size)
        val entry = entries.first()
        assertEquals("com.example.other", entry.packageName)
        assertEquals("Other", entry.label)
        assertTrue(entry.isSystem)
        assertEquals(
            ComponentName("com.example.other", "com.example.other.MainActivity"),
            entry.launchIntent.component,
        )
    }

    @Test
    fun `excludes our own package`() = runTest {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        shadowOf(context.packageManager).addResolveInfoForIntent(
            launchIntent,
            ResolveInfo().apply {
                activityInfo = ActivityInfo().apply {
                    packageName = context.packageName
                    name = "com.crowleysimon.launcher.MainActivity"
                    applicationInfo = ApplicationInfo().apply {
                        packageName = context.packageName
                        nonLocalizedLabel = "Launcher"
                    }
                }
            },
        )

        val entries = PackageManagerSource(context, UnconfinedTestDispatcher()).query()

        assertTrue(entries.none { it.packageName == context.packageName })
    }
}
