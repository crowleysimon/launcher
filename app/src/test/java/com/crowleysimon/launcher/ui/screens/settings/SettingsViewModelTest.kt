package com.crowleysimon.launcher.ui.screens.settings

import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeHomeRole
import com.crowleysimon.launcher.testing.FakeNotificationAccess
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule val mainRule = MainDispatcherRule(mainDispatcher)

    private val role = FakeHomeRole(initialHeld = false)
    private val access = FakeNotificationAccess()
    private val launcher = FakeAppLauncher()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        settings = testSettingsStore(ApplicationProvider.getApplicationContext(), scope)
        viewModel = SettingsViewModel(role, settings, access, launcher)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun TestScope.recordEvents(): MutableList<SettingsEvent> {
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch { viewModel.events.collect { events += it } }
        return events
    }

    @Test
    fun `state reflects the role, counts, access and style`() = runTest(mainDispatcher) {
        settings.hide("com.a.camera")
        settings.filter("com.a.chat")
        access.setGranted(true)
        role.setHeld(true)
        runCurrent()

        val state = viewModel.state.value
        assertTrue(state.roleHeld)
        assertEquals(1, state.hiddenCount)
        assertEquals(1, state.filteredCount)
        assertTrue(state.notificationAccessGranted)
        assertEquals(HintBarStyle.DEFAULT, state.hintBarStyle)
    }

    @Test
    fun `requesting the home role launches the system intent`() = runTest(mainDispatcher) {
        viewModel.activate(row = 0)
        runCurrent()

        assertEquals(1, role.requestCount)
        assertEquals(
            FakeHomeRole.REQUEST_ACTION,
            launcher.launched.single().action,
        )
    }

    @Test
    fun `requesting the role when already held opens home settings`() = runTest(mainDispatcher) {
        role.setHeld(true)
        viewModel.activate(row = 0)
        runCurrent()

        assertEquals(0, role.requestCount)
        assertEquals(
            Settings.ACTION_HOME_SETTINGS,
            launcher.launched.single().action,
        )
    }

    @Test
    fun `hidden apps row asks the screen to push`() = runTest(mainDispatcher) {
        val events = recordEvents()
        viewModel.activate(row = 1)
        runCurrent()

        assertEquals(listOf(SettingsEvent.OpenHiddenApps), events)
    }

    @Test
    fun `notification filter row asks the screen to push`() = runTest(mainDispatcher) {
        val events = recordEvents()
        viewModel.activate(row = 2)
        runCurrent()

        assertEquals(listOf(SettingsEvent.OpenNotificationFilter), events)
    }

    @Test
    fun `hint bar row cycles and persists the style`() = runTest(mainDispatcher) {
        viewModel.activate(row = 4)
        runCurrent()

        assertEquals(HintBarStyle.COMPACT, settings.hintBarStyle.first())
        assertEquals(HintBarStyle.COMPACT, viewModel.state.value.hintBarStyle)
    }

    @Test
    fun `cycling wraps in both directions`() = runTest(mainDispatcher) {
        viewModel.cycleHintBarStyle(-1)
        runCurrent()
        assertEquals(HintBarStyle.OFF, settings.hintBarStyle.first())

        viewModel.cycleHintBarStyle(1)
        runCurrent()
        assertEquals(HintBarStyle.DEFAULT, settings.hintBarStyle.first())
    }

    @Test
    fun `two rapid cycles advance twice`() = runTest(mainDispatcher) {
        viewModel.cycleHintBarStyle(1)
        viewModel.cycleHintBarStyle(1)
        runCurrent()

        assertEquals(HintBarStyle.OFF, settings.hintBarStyle.first())
    }

    @Test
    fun `the dim row cycles the wallpaper scrim`() = runTest(mainDispatcher) {
        assertEquals(0.55f, viewModel.state.value.wallpaperDim, 0.0001f)

        viewModel.activate(row = 5)
        runCurrent()

        assertEquals(0.7f, settings.wallpaperDim.first(), 0.0001f)
        assertEquals(0.7f, viewModel.state.value.wallpaperDim, 0.0001f)

        viewModel.cycleWallpaperDim(-1)
        runCurrent()
        assertEquals(0.55f, settings.wallpaperDim.first(), 0.0001f)
    }
}
