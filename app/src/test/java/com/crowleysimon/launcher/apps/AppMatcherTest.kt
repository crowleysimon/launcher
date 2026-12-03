package com.crowleysimon.launcher.apps

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppMatcherTest {
    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent(),
    )

    @Test
    fun `empty query matches everything`() {
        assertTrue(AppMatcher.matches("Launcher", ""))
    }

    @Test
    fun `a word start matches`() {
        assertTrue(AppMatcher.matches("Launcher", "52"))
    }

    @Test
    fun `a third digit narrows the match`() {
        assertTrue(AppMatcher.matches("Launcher", "528"))
        assertFalse(AppMatcher.matches("Launcher", "529"))
    }

    @Test
    fun `a later word matches alone`() {
        assertTrue(AppMatcher.matches("Play Store", "78673"))
    }

    @Test
    fun `a separator matches consecutive words`() {
        assertTrue(AppMatcher.matches("Google Maps", "460627"))
    }

    @Test
    fun `a separator rejects the wrong order`() {
        assertFalse(AppMatcher.matches("Google Maps", "627046"))
    }

    @Test
    fun `accented labels fold before matching`() {
        assertTrue(AppMatcher.matches("Café", "223"))
    }

    @Test
    fun `a query longer than every word does not match`() {
        assertFalse(AppMatcher.matches("Maps", "62778"))
    }

    @Test
    fun `filter drops hidden packages and keeps order`() {
        val entries = listOf(
            app("com.a.launcher", "Launcher"),
            app("com.a.calendar", "Calendar"),
            app("com.a.maps", "Maps"),
        )

        val result = AppMatcher.filter(entries, query = "", hidden = setOf("com.a.calendar"))

        assertEquals(listOf("com.a.launcher", "com.a.maps"), result.map { it.packageName })
    }

    @Test
    fun `filter applies the query`() {
        val entries = listOf(
            app("com.a.launcher", "Launcher"),
            app("com.a.maps", "Maps"),
        )

        val result = AppMatcher.filter(entries, query = "52", hidden = emptySet())

        assertEquals(listOf("com.a.launcher"), result.map { it.packageName })
    }
}
