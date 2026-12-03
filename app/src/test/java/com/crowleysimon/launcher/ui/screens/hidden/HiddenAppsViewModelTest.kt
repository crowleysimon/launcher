package com.crowleysimon.launcher.ui.screens.hidden

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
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
class HiddenAppsViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule val mainRule = MainDispatcherRule(mainDispatcher)

    private val source = FakePackageSource()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: HiddenAppsViewModel

    @Before
    fun setUp() {
        settings = testSettingsStore(ApplicationProvider.getApplicationContext(), scope)
        val repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope)
        viewModel = HiddenAppsViewModel(repository, settings, FakeIconLoader())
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
    fun `lists only hidden installed apps`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"), app("com.a.maps", "Maps"))
        settings.hide("com.a.maps")
        runCurrent()

        assertEquals(listOf("Maps"), viewModel.state.value.apps.map { it.label })
    }

    @Test
    fun `hidden apps that are uninstalled drop off`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.hide("com.a.gone")
        runCurrent()

        assertEquals(emptyList<String>(), viewModel.state.value.apps.map { it.packageName })
    }

    @Test
    fun `unhide removes the app from the list`() = runTest(mainDispatcher) {
        catalogue(app("com.a.maps", "Maps"))
        settings.hide("com.a.maps")
        runCurrent()

        viewModel.unhide("com.a.maps")
        runCurrent()

        assertEquals(emptySet<String>(), settings.hidden.first())
        assertEquals(emptyList<String>(), viewModel.state.value.apps.map { it.packageName })
    }
}
