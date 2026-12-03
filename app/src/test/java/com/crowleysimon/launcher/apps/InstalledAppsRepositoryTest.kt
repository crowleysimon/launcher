package com.crowleysimon.launcher.apps

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InstalledAppsRepositoryTest {
    private val source = FakePackageSource()
    private val scopes = mutableListOf<CoroutineScope>()

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    private fun entry(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent(),
    )

    /** The repository owns a scope; give it one the test can cancel. */
    private fun TestScope.repository(): Pair<InstalledAppsRepository, SettingsStore> {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
        scopes += scope
        val settings = testSettingsStore(
            ApplicationProvider.getApplicationContext(),
            scope,
        )
        val repository = InstalledAppsRepository(
            source = source,
            settings = settings,
            io = UnconfinedTestDispatcher(testScheduler),
            scope = scope,
        )
        return repository to settings
    }

    @Test
    fun `loads sorted entries on start`() = runTest {
        source.entries = listOf(entry("com.b", "Beta"), entry("com.a", "Alpha"))

        val (repository, _) = repository()
        val entries = repository.entries.first { it.isNotEmpty() }

        assertFalse(repository.failed.value)
        assertEquals(listOf("Alpha", "Beta"), entries.map { it.label })
    }

    @Test
    fun `a change signal refreshes the catalogue`() = runTest {
        val (repository, _) = repository()
        assertEquals(0, repository.entries.value.size)

        source.entries = listOf(entry("com.a", "Alpha"))
        source.notifyChange()
        advanceUntilIdle()

        assertEquals(listOf("com.a"), repository.entries.first { it.isNotEmpty() }.map { it.packageName })
    }

    @Test
    fun `a failed query keeps the last entries and flags the failure`() = runTest {
        source.entries = listOf(entry("com.a", "Alpha"))
        val (repository, _) = repository()
        repository.entries.first { it.isNotEmpty() }

        source.failNextQuery = true
        repository.refresh()

        assertTrue(repository.failed.value)
        assertEquals(listOf("com.a"), repository.entries.value.map { it.packageName })
    }

    @Test
    fun `entry lookup finds by package`() = runTest {
        source.entries = listOf(entry("com.a", "Alpha"))
        val (repository, _) = repository()
        repository.entries.first { it.isNotEmpty() }

        assertEquals("Alpha", repository.entry("com.a")?.label)
        assertNull(repository.entry("com.missing"))
        assertEquals("Alpha", repository.entry("com.a")?.installedLabel)
    }

    @Test
    fun `a custom label overrides the name and re-sorts`() = runTest {
        source.entries = listOf(
            entry("com.a.alpha", "Alpha"),
            entry("com.b.zeta", "Zeta"),
        )
        val (repository, settings) = repository()
        repository.entries.first { it.isNotEmpty() }

        settings.setLabel("com.b.zeta", "Aardvark")

        val entries = repository.entries.first { it.firstOrNull()?.packageName == "com.b.zeta" }
        assertEquals(listOf("Aardvark", "Alpha"), entries.map { it.label })
        assertEquals("Zeta", entries.first().installedLabel)
    }

    @Test
    fun `clearing a custom label restores the installed name`() = runTest {
        source.entries = listOf(entry("com.a.alpha", "Alpha"))
        val (repository, settings) = repository()
        repository.entries.first { it.isNotEmpty() }

        settings.setLabel("com.a.alpha", "Al")
        repository.entries.first { it.firstOrNull()?.label == "Al" }

        settings.clearLabel("com.a.alpha")
        val restored = repository.entries.first { it.firstOrNull()?.label == "Alpha" }

        assertEquals("Alpha", restored.first().label)
    }
}
