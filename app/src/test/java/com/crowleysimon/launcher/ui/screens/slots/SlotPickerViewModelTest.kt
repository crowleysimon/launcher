package com.crowleysimon.launcher.ui.screens.slots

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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SlotPickerViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule val mainRule = MainDispatcherRule(mainDispatcher)

    private val source = FakePackageSource()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var repository: InstalledAppsRepository
    private lateinit var viewModel: SlotPickerViewModel

    @Before
    fun setUp() {
        settings = testSettingsStore(ApplicationProvider.getApplicationContext(), scope)
        repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope)
        viewModel = SlotPickerViewModel(repository, settings)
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

    private fun TestScope.recordEvents(): MutableList<SlotPickerEvent> {
        val events = mutableListOf<SlotPickerEvent>()
        backgroundScope.launch { viewModel.events.collect { events += it } }
        return events
    }

    @Test
    fun `lists nine slots with the current occupants`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.assignSlot(0, "com.a.camera")
        viewModel.bind("com.a.camera")
        runCurrent()

        val state = viewModel.state.value
        assertEquals(9, state.slots.size)
        assertEquals("Camera", state.slots[0].label)
        assertNull(state.slots[1].label)
        assertEquals("Camera", state.appLabel)
    }

    @Test
    fun `assign pins the app and emits`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        viewModel.bind("com.a.camera")
        val events = recordEvents()
        runCurrent()

        viewModel.assign(index = 4)
        runCurrent()

        assertEquals("com.a.camera", settings.slots.first()[4])
        assertEquals(listOf(SlotPickerEvent.Assigned), events)
    }

    @Test
    fun `assign moves an app pinned elsewhere`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.assignSlot(0, "com.a.camera")
        viewModel.bind("com.a.camera")
        runCurrent()

        viewModel.assign(index = 6)
        runCurrent()

        val slots = settings.slots.first()
        assertNull(slots[0])
        assertEquals("com.a.camera", slots[6])
    }
}
