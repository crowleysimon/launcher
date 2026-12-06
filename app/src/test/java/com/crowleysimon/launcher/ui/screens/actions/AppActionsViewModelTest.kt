package com.crowleysimon.launcher.ui.screens.actions

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.launcher.ui.NotificationAccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppActionsViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule val mainRule = MainDispatcherRule(mainDispatcher)

    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var repository: InstalledAppsRepository
    private lateinit var viewModel: AppActionsViewModel

    @Before
    fun setUp() {
        settings = testSettingsStore(ApplicationProvider.getApplicationContext(), scope)
        repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope)
        viewModel = newViewModel()
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    /**
     * Builds the view model with the access seam when it exists. Reflecting on
     * the constructor keeps this test source compiling against the tree before
     * the fix, where there is no seam to pass.
     */
    private fun newViewModel(
        access: NotificationAccess = FakeNotificationAccess(initialGranted = true),
    ): AppActionsViewModel {
        val constructor = AppActionsViewModel::class.java.constructors.single()
        return if (constructor.parameterCount == 4) {
            constructor.newInstance(repository, settings, access, launcher) as AppActionsViewModel
        } else {
            constructor.newInstance(repository, settings, launcher) as AppActionsViewModel
        }
    }

    private fun app(packageName: String, label: String, isSystem: Boolean = false) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = isSystem,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun catalogue(vararg entries: AppEntry) {
        source.entries = entries.toList()
        source.notifyChange()
    }

    private fun TestScope.recordEvents(): MutableList<AppActionsEvent> {
        val events = mutableListOf<AppActionsEvent>()
        backgroundScope.launch { viewModel.events.collect { events += it } }
        return events
    }

    @Test
    fun `unpinned user app offers assign, hide, filter, info and uninstall`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        viewModel.bind("com.a.camera")
        runCurrent()

        assertEquals(
            listOf(
                AppAction.AssignSlot,
                AppAction.Rename,
                AppAction.Hide,
                AppAction.FilterNotifications,
                AppAction.AppInfo,
                AppAction.Uninstall,
            ),
            viewModel.state.value.actions,
        )
        assertEquals("Camera", viewModel.state.value.label)
    }

    @Test
    fun `an allowed app offers filter after hide`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        viewModel.bind("com.a.camera")
        runCurrent()

        assertEquals(
            AppAction.FilterNotifications,
            viewModel.state.value.actions[3],
        )
    }

    @Test
    fun `a filtered app offers allow instead`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.filter("com.a.camera")
        viewModel.bind("com.a.camera")
        runCurrent()

        assertTrue(AppAction.FilterNotifications !in viewModel.state.value.actions)
        assertTrue(AppAction.AllowNotifications in viewModel.state.value.actions)
    }

    @Test
    fun `filter and allow write the filter set`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        viewModel.bind("com.a.camera")
        runCurrent()

        viewModel.activate(AppAction.FilterNotifications)
        runCurrent()
        assertEquals(setOf("com.a.camera"), settings.filtered.first())

        viewModel.activate(AppAction.AllowNotifications)
        runCurrent()
        assertEquals(emptySet<String>(), settings.filtered.first())
    }

    @Test
    fun `without notification access filtering still stores the filter`() =
        runTest(mainDispatcher) {
            val noAccess = FakeNotificationAccess(initialGranted = false)
            val viewModel = newViewModel(noAccess)
            catalogue(app("com.a.camera", "Camera"))
            viewModel.bind("com.a.camera")
            runCurrent()

            assertEquals(false, viewModel.state.value.notificationAccessGranted)
            assertEquals(AppAction.FilterNotifications, viewModel.state.value.actions[3])

            viewModel.activate(AppAction.FilterNotifications)
            runCurrent()

            // The filter is queued even though no notification will be
            // dismissed until the grant arrives.
            assertEquals(setOf("com.a.camera"), settings.filtered.first())
            assertTrue(launcher.launched.isEmpty())
        }

    @Test
    fun `pinned app offers move and remove slot`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.assignSlot(3, "com.a.camera")
        viewModel.bind("com.a.camera")
        runCurrent()

        assertEquals(
            listOf(
                AppAction.AssignSlot,
                AppAction.RemoveSlot,
                AppAction.Rename,
                AppAction.Hide,
                AppAction.FilterNotifications,
                AppAction.AppInfo,
                AppAction.Uninstall,
            ),
            viewModel.state.value.actions,
        )
    }

    @Test
    fun `pinned app can move to another slot without duplicating the pin`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.assignSlot(3, "com.a.camera")
        viewModel.bind("com.a.camera")
        runCurrent()

        // Move is exposed alongside remove.
        assertTrue(AppAction.AssignSlot in viewModel.state.value.actions)
        viewModel.activate(AppAction.AssignSlot)
        runCurrent()

        // Picking another slot (as the picker does) moves the existing pin.
        settings.assignSlot(7, "com.a.camera")
        runCurrent()

        assertEquals(8, viewModel.state.value.pinnedSlot)
        val slots = settings.slots.first()
        assertEquals("com.a.camera", slots[7])
        assertNull(slots[3])
        assertEquals(1, slots.count { it == "com.a.camera" })
    }

    @Test
    fun `system apps cannot be uninstalled`() = runTest(mainDispatcher) {
        catalogue(app("com.android.settings", "Settings", isSystem = true))
        viewModel.bind("com.android.settings")
        runCurrent()

        assertTrue(AppAction.Uninstall !in viewModel.state.value.actions)
    }

    @Test
    fun `removing a slot clears the pin`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.assignSlot(3, "com.a.camera")
        viewModel.bind("com.a.camera")
        runCurrent()

        viewModel.activate(AppAction.RemoveSlot)
        runCurrent()

        assertEquals(null, settings.slots.first()[3])
    }

    @Test
    fun `hide asks before writing the hidden set or popping`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        viewModel.bind("com.a.camera")
        val events = recordEvents()
        runCurrent()

        viewModel.activate(AppAction.Hide)
        runCurrent()

        // One activation only asks: nothing is hidden and the menu does not pop.
        assertEquals(emptySet<String>(), settings.hidden.first())
        assertTrue(AppActionsEvent.Pop !in events)
    }

    @Test
    fun `confirming hide writes the hidden set and pops`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        viewModel.bind("com.a.camera")
        val events = recordEvents()
        runCurrent()

        // Reached by name so this source still compiles against the tree before
        // the fix (the proof's red run).
        AppActionsViewModel::class.java
            .getDeclaredMethod("confirmHide")
            .invoke(viewModel)
        runCurrent()

        assertEquals(setOf("com.a.camera"), settings.hidden.first())
        assertEquals(listOf(AppActionsEvent.Pop), events)
    }

    @Test
    fun `assign opens the slot picker`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        viewModel.bind("com.a.camera")
        val events = recordEvents()
        runCurrent()

        viewModel.activate(AppAction.AssignSlot)
        runCurrent()

        assertEquals(listOf(AppActionsEvent.OpenSlotPicker), events)
    }

    @Test
    fun `app info opens the system details screen`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        viewModel.bind("com.a.camera")
        runCurrent()

        viewModel.activate(AppAction.AppInfo)
        runCurrent()

        assertEquals(
            "android.settings.APPLICATION_DETAILS_SETTINGS",
            launcher.launched.single().action,
        )
        assertEquals("package:com.a.camera", launcher.launched.single().data.toString())
    }

    @Test
    fun `uninstall asks first and then fires the system intent`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        viewModel.bind("com.a.camera")
        val events = recordEvents()
        runCurrent()

        viewModel.activate(AppAction.Uninstall)
        runCurrent()
        assertEquals(listOf(AppActionsEvent.ConfirmUninstall), events)
        assertTrue(launcher.launched.isEmpty())

        viewModel.confirmUninstall()
        runCurrent()
        assertEquals("android.intent.action.DELETE", launcher.launched.single().action)
        assertEquals("package:com.a.camera", launcher.launched.single().data.toString())
    }

    @Test
    fun `a vanished app has no actions`() = runTest(mainDispatcher) {
        viewModel.bind("com.a.gone")
        runCurrent()

        assertTrue(viewModel.state.value.actions.isEmpty())
    }

    @Test
    fun `a renamed app keeps rename and gains reset`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.setLabel("com.a.camera", "Cam")
        viewModel.bind("com.a.camera")
        runCurrent()

        // Rename stays put so a custom label can be edited again; Reset name is
        // added after it rather than replacing it.
        assertEquals(
            listOf(
                AppAction.AssignSlot,
                AppAction.Rename,
                AppAction.ResetName,
                AppAction.Hide,
                AppAction.FilterNotifications,
                AppAction.AppInfo,
                AppAction.Uninstall,
            ),
            viewModel.state.value.actions,
        )
        assertEquals("Cam", viewModel.state.value.label)
    }

    @Test
    fun `reset asks before clearing the custom label`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        settings.setLabel("com.a.camera", "Cam")
        viewModel.bind("com.a.camera")
        val events = recordEvents()
        runCurrent()

        viewModel.activate(AppAction.ResetName)
        runCurrent()

        // One activation only asks: the label survives and the screen gets an
        // event to confirm. Clearing on confirm is proven in AppActionsScreenTest.
        assertEquals(1, events.size)
        assertEquals(mapOf("com.a.camera" to "Cam"), settings.labels.first())
    }

    @Test
    fun `rename opens the rename screen`() = runTest(mainDispatcher) {
        catalogue(app("com.a.camera", "Camera"))
        viewModel.bind("com.a.camera")
        val events = recordEvents()
        runCurrent()

        viewModel.activate(AppAction.Rename)
        runCurrent()

        assertEquals(listOf(AppActionsEvent.OpenRename), events)
    }
}
