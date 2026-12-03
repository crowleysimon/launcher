package com.crowleysimon.launcher.apps

import android.content.Intent
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppSorterTest {
    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent(),
    )

    @Test
    fun `sorts case insensitively by label`() {
        val entries = listOf(
            app("com.z", "zeta"),
            app("com.a", "Alpha"),
            app("com.b", "beta"),
        )

        val result = AppSorter.sortedByLabel(entries, Locale.ENGLISH)

        assertEquals(listOf("Alpha", "beta", "zeta"), result.map { it.label })
    }

    @Test
    fun `ties break by package name`() {
        val entries = listOf(
            app("com.z.app", "Notes"),
            app("com.a.app", "Notes"),
        )

        val result = AppSorter.sortedByLabel(entries, Locale.ENGLISH)

        assertEquals(listOf("com.a.app", "com.z.app"), result.map { it.packageName })
    }
}
