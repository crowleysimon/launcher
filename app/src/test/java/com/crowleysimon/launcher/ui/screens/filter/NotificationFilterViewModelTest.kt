package com.crowleysimon.launcher.ui.screens.filter

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakeNotificationAccess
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationFilterViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule val mainRule = MainDispatcherRule(mainDispatcher)

    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val access = FakeNotificationAccess()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: NotificationFilterViewModel

    @Before
    fun setUp() {
        settings = testSettingsStore(ApplicationProvider.getApplicationContext(), scope)
        viewModel = NotificationFilterViewModel(
            InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            settings,
            access,
            launcher,
            FakeIconLoader(),
        )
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

    @Test
    fun `apps start allowed and reflect the persisted filter set`() = runTest(mainDispatcher) {
        source.entries = listOf(app("com.a.chat", "Chat"))
        source.notifyChange()
        settings.filter("com.a.chat")
        runCurrent()

        val state = viewModel.state.value
        assertFalse(state.accessGranted)
        // Intent carries Robolectric shadow data, so compare the fields that matter.
        assertEquals(
            listOf("com.a.chat" to true),
            state.apps.map { it.entry.packageName to it.filtered },
        )
    }

    @Test
    fun filteredAppsComeFirstAndEachGroupStaysAlphabetical() = runTest(mainDispatcher) {
        source.entries = listOf(
            app("com.zulu", "Zulu"),
            app("com.alpha", "Alpha"),
            app("com.bravo", "Bravo"),
        )
        source.notifyChange()
        runCurrent()

        assertEquals(
            listOf("Alpha", "Bravo", "Zulu"),
            viewModel.state.value.apps.map { it.entry.label },
        )

        settings.filter("com.zulu")
        runCurrent()

        assertEquals(
            listOf("Zulu" to true, "Alpha" to false, "Bravo" to false),
            viewModel.state.value.apps.map { it.entry.label to it.filtered },
        )

        settings.filter("com.bravo")
        runCurrent()

        assertEquals(
            listOf("Bravo" to true, "Zulu" to true, "Alpha" to false),
            viewModel.state.value.apps.map { it.entry.label to it.filtered },
        )
    }

    @Test
    fun `toggling filters and unfilters`() = runTest(mainDispatcher) {
        source.entries = listOf(app("com.a.chat", "Chat"))
        source.notifyChange()
        runCurrent()

        viewModel.toggle("com.a.chat")
        runCurrent()
        assertEquals(setOf("com.a.chat"), settings.filtered.first())

        viewModel.toggle("com.a.chat")
        runCurrent()
        assertEquals(emptySet<String>(), settings.filtered.first())
    }

    @Test
    fun `grant launches the access screen`() = runTest(mainDispatcher) {
        viewModel.grant()
        runCurrent()

        assertEquals(
            FakeNotificationAccess.REQUEST_ACTION,
            launcher.launched.single().action,
        )
    }

    @Test
    fun `grant with no system screen does nothing`() = runTest(mainDispatcher) {
        access.intent = null

        viewModel.grant()
        runCurrent()

        assertTrue(launcher.launched.isEmpty())
    }
}
