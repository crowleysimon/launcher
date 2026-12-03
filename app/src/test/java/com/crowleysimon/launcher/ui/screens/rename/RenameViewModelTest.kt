package com.crowleysimon.launcher.ui.screens.rename

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RenameViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule val mainRule = MainDispatcherRule(mainDispatcher)

    private val source = FakePackageSource()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var repository: InstalledAppsRepository
    private lateinit var viewModel: RenameViewModel

    @Before
    fun setUp() {
        settings = testSettingsStore(ApplicationProvider.getApplicationContext(), scope)
        repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope)
        viewModel = RenameViewModel(repository, settings)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun catalogue(vararg entries: AppEntry) {
        source.entries = entries.toList()
        source.notifyChange()
    }

    private fun TestScope.recordEvents(): MutableList<RenameEvent> {
        val events = mutableListOf<RenameEvent>()
        backgroundScope.launch { viewModel.events.collect { events += it } }
        return events
    }

    @Test
    fun `bind prefills the displayed name`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        repository.entries.first { it.isNotEmpty() }

        viewModel.bind("com.a.camera")
        runCurrent()

        assertEquals("Camera", viewModel.state.value.text)
        assertEquals("Camera", viewModel.state.value.installedLabel)
    }

    @Test
    fun `saving a new name stores a custom label`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        repository.entries.first { it.isNotEmpty() }
        viewModel.bind("com.a.camera")
        val events = recordEvents()
        runCurrent()

        viewModel.onTextChange("Cam")
        viewModel.save()
        runCurrent()

        assertEquals(mapOf("com.a.camera" to "Cam"), settings.labels.first())
        assertEquals(listOf(RenameEvent.Saved), events)
        assertEquals("Cam", repository.entry("com.a.camera")?.label)
    }

    @Test
    fun `saving the installed name clears a custom label`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.setLabel("com.a.camera", "Cam")
        repository.entries.first { it.firstOrNull()?.label == "Cam" }
        viewModel.bind("com.a.camera")
        runCurrent()

        viewModel.onTextChange("Camera")
        viewModel.save()
        runCurrent()

        assertEquals(emptyMap<String, String>(), settings.labels.first())
    }

    @Test
    fun `saving a blank name clears the custom label`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.setLabel("com.a.camera", "Cam")
        repository.entries.first { it.firstOrNull()?.label == "Cam" }
        viewModel.bind("com.a.camera")
        runCurrent()

        viewModel.onTextChange("   ")
        viewModel.save()
        runCurrent()

        assertEquals(emptyMap<String, String>(), settings.labels.first())
    }

    @Test
    fun `the name is capped`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        repository.entries.first { it.isNotEmpty() }
        viewModel.bind("com.a.camera")

        viewModel.onTextChange("x".repeat(100))
        runCurrent()

        assertEquals(24, viewModel.state.value.text.length)
    }
}
