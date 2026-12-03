package com.crowleysimon.launcher.ui.screens.log

import android.app.PendingIntent
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.notifications.NotificationOpenTargets
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.FakeNotificationLog
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import java.time.Clock
import java.time.ZoneOffset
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationLogViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule val mainRule = MainDispatcherRule(mainDispatcher)

    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val access = FakeNotificationAccess()
    private val log = FakeNotificationLog()
    private val openTargets = NotificationOpenTargets()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: NotificationLogViewModel

    @Before
    fun setUp() {
        settings = testSettingsStore(ApplicationProvider.getApplicationContext(), scope)
        viewModel = NotificationLogViewModel(
            log = log,
            repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            openTargets = openTargets,
            access = access,
            launcher = launcher,
            iconLoader = FakeIconLoader(),
            clock = Clock.fixed(java.time.Instant.parse("2026-09-22T14:32:00Z"), ZoneOffset.UTC),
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

    private fun entry(key: String = "k", packageName: String = "com.a.chat") = FilteredNotification(
        key = key,
        packageName = packageName,
        title = "Ada",
        text = "Lunch?",
        postedAt = 0L,
    )

    @Test
    fun `items map to the app label and fall back to the package`() = runTest(mainDispatcher) {
        source.entries = listOf(app("com.a.chat", "Chat"))
        source.notifyChange()
        log.seed(entry(), entry(key = "k2", packageName = "com.a.gone"))
        runCurrent()

        val items = viewModel.state.value.items
        assertEquals(listOf("Chat", "com.a.gone"), items.map { it.appLabel })
    }

    @Test
    fun `a successful app launch removes the entry`() = runTest(mainDispatcher) {
        source.entries = listOf(app("com.a.chat", "Chat"))
        source.notifyChange()
        log.seed(entry())
        runCurrent()

        viewModel.open(viewModel.state.value.items.single())
        runCurrent()

        assertTrue(log.entries.first().isEmpty())
        assertEquals("com.a.chat", launcher.launched.single().component?.packageName)
    }

    @Test
    fun `an open target is sent and removes the entry`() = runTest(mainDispatcher) {
        source.entries = listOf(app("com.a.chat", "Chat"))
        source.notifyChange()
        log.seed(entry())
        val pending = PendingIntent.getActivity(
            ApplicationProvider.getApplicationContext(),
            0,
            Intent(ApplicationProvider.getApplicationContext(), NotificationLogViewModelTest::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        openTargets.put("k", pending)
        runCurrent()

        viewModel.open(viewModel.state.value.items.single())
        runCurrent()

        assertTrue(log.entries.first().isEmpty())
        assertTrue(launcher.launched.isEmpty())
    }

    @Test
    fun `a cancelled target falls back to the app`() = runTest(mainDispatcher) {
        source.entries = listOf(app("com.a.chat", "Chat"))
        source.notifyChange()
        log.seed(entry())
        val pending = PendingIntent.getActivity(
            ApplicationProvider.getApplicationContext(),
            0,
            Intent("com.a.chat.OPEN"),
            PendingIntent.FLAG_IMMUTABLE,
        )
        pending.cancel()
        openTargets.put("k", pending)
        runCurrent()

        viewModel.open(viewModel.state.value.items.single())
        runCurrent()

        assertEquals("com.a.chat", launcher.launched.single().component?.packageName)
        assertTrue(log.entries.first().isEmpty())
    }

    @Test
    fun `an uninstalled app keeps the entry and shows an error`() = runTest(mainDispatcher) {
        log.seed(entry(packageName = "com.a.gone"))
        runCurrent()

        viewModel.open(viewModel.state.value.items.single())
        runCurrent()

        assertEquals(1, log.entries.first().size)
        assertEquals("com.a.gone", viewModel.state.value.launchError)
    }

    @Test
    fun `a failed open message clears after the timeout`() = runTest(mainDispatcher) {
        log.seed(entry(packageName = "com.a.gone"))
        runCurrent()

        viewModel.open(viewModel.state.value.items.single())
        runCurrent()
        assertEquals("com.a.gone", viewModel.state.value.launchError)

        advanceTimeBy(2_600)
        runCurrent()

        assertNull(viewModel.state.value.launchError)
    }

    @Test
    fun `clear empties the log`() = runTest(mainDispatcher) {
        log.seed(entry(), entry(key = "k2"))
        runCurrent()

        viewModel.clear()
        runCurrent()

        assertTrue(log.entries.first().isEmpty())
    }

    @Test
    fun `a failing clear leaves the log and does not crash`() = runTest(mainDispatcher) {
        log.seed(entry())
        runCurrent()
        log.failNextWrite = true

        viewModel.clear()
        runCurrent()

        assertEquals(1, log.entries.first().size)
    }

    @Test
    fun `a failing remove keeps the entry and does not crash`() = runTest(mainDispatcher) {
        source.entries = listOf(app("com.a.chat", "Chat"))
        source.notifyChange()
        log.seed(entry())
        runCurrent()
        log.failNextWrite = true

        viewModel.open(viewModel.state.value.items.single())
        runCurrent()

        assertEquals(1, log.entries.first().size)
    }

    @Test
    fun `clearing drops the open targets of removed entries`() = runTest(mainDispatcher) {
        source.entries = listOf(app("com.a.chat", "Chat"))
        source.notifyChange()
        log.seed(entry())
        val pending = PendingIntent.getActivity(
            ApplicationProvider.getApplicationContext(),
            0,
            Intent("com.a.chat.OPEN"),
            PendingIntent.FLAG_IMMUTABLE,
        )
        openTargets.put("k", pending)
        runCurrent()

        viewModel.clear()
        runCurrent()

        assertNull(openTargets.get("k"))
    }
}
