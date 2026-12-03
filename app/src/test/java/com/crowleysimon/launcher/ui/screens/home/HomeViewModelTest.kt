package com.crowleysimon.launcher.ui.screens.home

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakeNotificationLog
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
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
class HomeViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule val mainRule = MainDispatcherRule(mainDispatcher)

    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val log = FakeNotificationLog()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var repository: InstalledAppsRepository

    @Before
    fun setUp() {
        settings = testSettingsStore(ApplicationProvider.getApplicationContext(), scope)
        repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope)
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

    private fun viewModel() =
        HomeViewModel(repository, settings, launcher, FakeIconLoader(), log)

    private suspend fun catalogue(vararg entries: AppEntry) {
        source.entries = entries.toList()
        source.notifyChange()
    }

    @Test
    fun `seeds once from installed candidates`() = runTest(mainDispatcher) {
        catalogue(
            app("com.android.dialer", "Phone"),
            app("com.android.messaging", "Messages"),
            app("com.android.settings", "Settings"),
        )
        viewModel()
        runCurrent()

        val slots = settings.slots.first()
        assertEquals("com.android.dialer", slots[0])
        assertEquals("com.android.messaging", slots[1])
        assertEquals("com.android.settings", slots[2])
        assertNull(slots[3])
        assertTrue(settings.seeded.first())
    }

    @Test
    fun `a fresh start never publishes a half-seeded grid`() = runTest(mainDispatcher) {
        catalogue(
            app("com.android.dialer", "Phone"),
            app("com.android.messaging", "Messages"),
            app("com.android.settings", "Settings"),
        )
        val empty = List<String?>(9) { null }
        val published = mutableListOf<List<String?>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            settings.slots.collect { published += it }
        }
        runCurrent()

        val vm = viewModel()
        runCurrent()

        assertTrue(settings.seeded.first())
        val filled = settings.slots.first()
        assertEquals("com.android.dialer", vm.state.value.slots[0].assignedPackage)
        assertEquals("com.android.messaging", vm.state.value.slots[1].assignedPackage)
        assertEquals("com.android.settings", vm.state.value.slots[2].assignedPackage)

        assertTrue("the fully seeded grid must be emitted", filled in published)
        published.forEach { slots ->
            assertTrue(
                "a half-seeded grid must never be published: $slots",
                slots == empty || slots == filled,
            )
        }
    }

    @Test
    fun `does not reseed after a slot is cleared`() = runTest(mainDispatcher) {
        catalogue(app("com.android.dialer", "Phone"), app("com.android.settings", "Settings"))
        viewModel()
        runCurrent()
        settings.clearSlot(0)

        // A later process start with the same (seeded) store must not refill it.
        viewModel()
        runCurrent()

        assertNull(settings.slots.first()[0])
    }

    @Test
    fun `a pinned app that disappears becomes a placeholder`() = runTest(mainDispatcher) {
        settings.assignSlot(0, "com.a.camera")
        catalogue(app("com.android.dialer", "Phone"))
        val vm = viewModel()
        runCurrent()

        val slot = vm.state.value.slots[0]
        assertEquals("com.a.camera", slot.assignedPackage)
        assertNull(slot.entry)
    }

    @Test
    fun `the filtered count follows the log`() = runTest(mainDispatcher) {
        log.seed(
            FilteredNotification("k", "com.a.chat", "Ada", "Lunch?", 1L),
        )
        val vm = viewModel()
        runCurrent()

        assertEquals(1, vm.state.value.filteredCount)
    }

    @Test
    fun `launching a populated slot starts its app`() = runTest(mainDispatcher) {
        val phone = app("com.android.dialer", "Phone")
        catalogue(phone)
        settings.assignSlot(0, phone.packageName)
        val vm = viewModel()
        runCurrent()

        vm.launchSlot(0)
        runCurrent()

        assertEquals(
            listOf("com.android.dialer"),
            launcher.launched.map { it.component?.packageName },
        )
    }

    @Test
    fun `launching an empty slot does nothing`() = runTest(mainDispatcher) {
        catalogue(app("com.android.dialer", "Phone"))
        val vm = viewModel()
        runCurrent()

        vm.launchSlot(4)
        runCurrent()

        assertTrue(launcher.launched.isEmpty())
    }

    @Test
    fun `a failed launch surfaces a message that clears`() = runTest(mainDispatcher) {
        val phone = app("com.android.dialer", "Phone")
        catalogue(phone)
        settings.assignSlot(0, phone.packageName)
        val vm = viewModel()
        runCurrent()
        launcher.succeed = false

        vm.launchSlot(0)
        runCurrent()
        assertEquals("Phone", vm.state.value.launchError?.label)

        advanceTimeBy(2_500)
        runCurrent()
        assertNull(vm.state.value.launchError)
    }

    @Test
    fun `call opens the dialer`() = runTest(mainDispatcher) {
        catalogue(app("com.android.dialer", "Phone"))
        viewModel()
        runCurrent()

        viewModel().openDialer()
        runCurrent()

        assertEquals("android.intent.action.DIAL", launcher.launched.single().action)
    }

    @Test
    fun `a failed dialer launch surfaces a message that clears`() = runTest(mainDispatcher) {
        catalogue(app("com.android.dialer", "Phone"))
        val vm = viewModel()
        runCurrent()
        launcher.succeed = false

        vm.openDialer()
        runCurrent()
        assertEquals(true, vm.state.value.dialerFailed)

        advanceTimeBy(2_500)
        runCurrent()
        assertEquals(false, vm.state.value.dialerFailed)
    }
}
