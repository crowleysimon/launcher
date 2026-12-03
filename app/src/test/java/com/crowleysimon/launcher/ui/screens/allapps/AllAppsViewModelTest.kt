package com.crowleysimon.launcher.ui.screens.allapps

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AllAppsViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule val mainRule = MainDispatcherRule(mainDispatcher)

    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var repository: InstalledAppsRepository
    private lateinit var viewModel: AllAppsViewModel

    @Before
    fun setUp() {
        settings = testSettingsStore(ApplicationProvider.getApplicationContext(), scope)
        repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope)
        viewModel = AllAppsViewModel(repository, settings, launcher, FakeIconLoader())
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

    @Test
    fun `digits build the query and filter`() = runTest(mainDispatcher) {
        catalogue(app("com.a.launcher", "Launcher"), app("com.a.camera", "Camera"))

        viewModel.onDigit(5)
        viewModel.onDigit(2)
        runCurrent()

        assertEquals("52", viewModel.state.value.query)
        assertEquals(listOf("Launcher"), viewModel.state.value.results.map { it.label })
    }

    @Test
    fun `zero separates words`() = runTest(mainDispatcher) {
        catalogue(app("com.a.maps", "Google Maps"), app("com.a.launcher", "Launcher"))

        listOf(4, 6, 0, 6, 2, 7).forEach(viewModel::onDigit)
        runCurrent()

        assertEquals(listOf("Google Maps"), viewModel.state.value.results.map { it.label })
    }

    @Test
    fun `back erases one digit then reports unhandled`() = runTest(mainDispatcher) {
        catalogue(app("com.a.launcher", "Launcher"))

        viewModel.onDigit(5)
        viewModel.onDigit(2)

        assertTrue(viewModel.onBack())
        runCurrent()
        assertEquals("5", viewModel.state.value.query)

        assertTrue(viewModel.onBack())
        runCurrent()
        assertEquals("", viewModel.state.value.query)

        assertFalse(viewModel.onBack())
    }

    @Test
    fun `back with only separators erases them`() = runTest(mainDispatcher) {
        catalogue(app("com.a.launcher", "Launcher"))

        viewModel.onDigit(0)

        assertTrue(viewModel.onBack())
        runCurrent()
        assertEquals("", viewModel.state.value.query)
        assertFalse(viewModel.onBack())
    }

    @Test
    fun `confirm launches the focused app`() = runTest(mainDispatcher) {
        catalogue(app("com.a.launcher", "Launcher"), app("com.a.camera", "Camera"))
        runCurrent()

        viewModel.setFocused("com.a.camera")
        viewModel.confirm()
        runCurrent()

        assertEquals(
            listOf("com.a.camera"),
            launcher.launched.map { it.component?.packageName },
        )
        assertNull(viewModel.state.value.launchError)
    }

    @Test
    fun `confirm falls back to the first result when nothing is focused`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"), app("com.a.launcher", "Launcher"))
        runCurrent()

        viewModel.confirm()
        runCurrent()

        assertEquals(
            listOf("com.a.camera"),
            launcher.launched.map { it.component?.packageName },
        )
    }

    @Test
    fun `a failed launch surfaces a transient message`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        runCurrent()
        launcher.succeed = false

        viewModel.confirm()
        runCurrent()
        assertEquals("Camera", viewModel.state.value.launchError?.label)

        advanceTimeBy(2_500)
        runCurrent()
        assertNull(viewModel.state.value.launchError)
    }

    @Test
    fun `assign mode assigns the slot and reports it`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        runCurrent()

        viewModel.setAssignSlot(3)
        viewModel.setFocused("com.a.camera")
        viewModel.confirm()
        runCurrent()

        assertEquals("com.a.camera", settings.slots.first()[2])
        assertEquals(3, viewModel.state.value.assignedSlot)
        assertEquals(3, viewModel.state.value.pinnedSlots["com.a.camera"])
        assertTrue(launcher.launched.isEmpty())

        viewModel.dismissAssigned()
        runCurrent()
        assertNull(viewModel.state.value.assignedSlot)
    }

    @Test
    fun `hidden apps are excluded`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"), app("com.a.launcher", "Launcher"))
        settings.hide("com.a.camera")
        runCurrent()

        assertEquals(listOf("Launcher"), viewModel.state.value.results.map { it.label })
        assertEquals(1, viewModel.state.value.hiddenCount)
    }

    @Test
    fun `clearing the query restores the full list`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"), app("com.a.launcher", "Launcher"))
        viewModel.onDigit(5)
        viewModel.onDigit(2)

        viewModel.clearQuery()
        runCurrent()

        assertEquals(2, viewModel.state.value.results.size)
    }

    @Test
    fun `a preserved dispose keeps the query for the return`() = runTest(mainDispatcher) {
        catalogue(app("com.a.launcher", "Launcher"))
        viewModel.onDigit(5)
        viewModel.onDigit(2)
        runCurrent()

        viewModel.keepQueryForReturn()
        viewModel.onScreenDisposed()
        runCurrent()
        assertEquals("52", viewModel.state.value.query)

        // The next dispose is a real pop: the query clears.
        viewModel.onScreenDisposed()
        runCurrent()
        assertEquals("", viewModel.state.value.query)
    }
}
