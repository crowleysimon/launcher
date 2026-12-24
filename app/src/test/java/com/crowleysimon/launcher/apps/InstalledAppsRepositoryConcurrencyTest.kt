package com.crowleysimon.launcher.apps

import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.testing.testSettingsStore
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InstalledAppsRepositoryConcurrencyTest {
    private val scopes = mutableListOf<CoroutineScope>()

    @After
    fun tearDown() {
        scopes.forEach(CoroutineScope::cancel)
    }

    private fun app(packageName: String, activity: String = "$packageName.Main") = AppEntry(
        packageName = packageName,
        activityName = activity,
        label = packageName,
        key = AppKey(0, packageName, activity),
    )

    private fun TestScope.repository(source: PackageSource): InstalledAppsRepository {
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        scopes += scope
        return InstalledAppsRepository(
            source,
            testSettingsStore(ApplicationProvider.getApplicationContext(), scope),
            UnconfinedTestDispatcher(testScheduler),
            scope,
        )
    }

    private class GatedSource : PackageSource {
        val responses = mutableListOf<CompletableDeferred<List<AppEntry>>>()
        val changesFlow = MutableSharedFlow<Unit>()
        val queryCount = AtomicInteger()
        var entriesAfterResume: List<AppEntry>? = null
        var failAfterResume = false
        override val changes: Flow<Unit> = changesFlow

        override suspend fun query(): List<AppEntry> {
            queryCount.incrementAndGet()
            if (failAfterResume) throw IllegalStateException("cached refresh unavailable")
            entriesAfterResume?.let { return it }
            return CompletableDeferred<List<AppEntry>>().also { responses += it }.await()
        }

        fun change() {
            changesFlow.tryEmit(Unit)
        }
    }

    @Test
    fun `an old success cannot overwrite the newer result`() = runTest {
        val source = GatedSource()
        val repository = repository(source)
        assertEquals(CatalogueStatus.Loading, repository.snapshot.value.status)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repository.refresh() }
        runCurrent()
        assertEquals(1, source.queryCount.get()) // coalesced, not one parallel job per event
        source.responses[0].complete(listOf(app("com.old")))
        runCurrent()
        assertEquals(2, source.queryCount.get())
        source.responses[1].complete(listOf(app("com.new")))
        runCurrent()
        assertEquals(CatalogueStatus.SuccessNonEmpty, repository.snapshot.value.status)
        assertEquals("com.new", repository.snapshot.value.entries.single().packageName)

        source.responses[0].complete(listOf(app("com.old")))
        runCurrent()
        assertEquals("com.new", repository.snapshot.value.entries.single().packageName)
        assertEquals(CatalogueStatus.SuccessNonEmpty, repository.snapshot.value.status)
    }

    @Test
    fun `old failure and new failure have explicit no-cache or cached states`() = runTest {
        val source = GatedSource()
        val repository = repository(source)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repository.refresh() }
        runCurrent()
        source.responses[0].completeExceptionally(IllegalStateException("old unavailable"))
        runCurrent()
        assertEquals(CatalogueStatus.Loading, repository.snapshot.value.status)
        source.responses[1].completeExceptionally(IllegalStateException("new unavailable"))
        runCurrent()
        assertEquals(CatalogueStatus.ErrorNoCache, repository.snapshot.value.status)

        source.entriesAfterResume = listOf(app("com.cached"))
        repository.refresh()
        assertEquals(CatalogueStatus.SuccessNonEmpty, repository.snapshot.value.status)
        source.failAfterResume = true
        repository.refresh()
        assertEquals(CatalogueStatus.ErrorWithCache, repository.snapshot.value.status)
        assertEquals("com.cached", repository.snapshot.value.entries.single().packageName)
    }

    @Test
    fun `successful same-version refresh advances icon identity`() = runTest {
        val source = GatedSource()
        val repository = repository(source)
        source.responses.single().complete(listOf(app("com.same")))
        runCurrent()
        val first = repository.snapshot.value.entries.single()
        source.entriesAfterResume = listOf(app("com.same"))
        repository.refresh()
        val second = repository.snapshot.value.entries.single()

        assertEquals(first.versionCode, second.versionCode)
        assertEquals(first.lastUpdateTime, second.lastUpdateTime)
        assertEquals(first.iconRevision + 1, second.iconRevision)
    }

    @Test
    fun `stable keys distinguish profiles activities and shortcut IDs`() {
        val personal = app("com.personal.mail").copy(
            key = AppKey(0, "com.personal.mail", "com.personal.mail.Inbox"),
        )
        val work = app("com.work.mail").copy(
            key = AppKey(10, "com.work.mail", "com.work.mail.Inbox"),
        )
        val secondActivity = personal.copy(
            activityName = "com.mail.Compose",
            key = AppKey(0, personal.packageName, "com.mail.Compose"),
        )
        val shortcut = personal.copy(
            key = AppKey(0, personal.packageName, personal.activityName, "new-message"),
        )
        val keys = setOf(personal.stableId, work.stableId, secondActivity.stableId, shortcut.stableId)

        assertEquals(keys.toString(), 4, keys.size)
        assertEquals(3, AppSorter.sortedByLabel(listOf(secondActivity, work, personal)).size)
        assertEquals(work, InstalledAppsRepository.resolve(listOf(work, personal), work.stableId))
        assertEquals(
            secondActivity,
            InstalledAppsRepository.resolve(listOf(secondActivity, personal), secondActivity.stableId),
        )
    }

    @Test
    fun `legacy package pin uses a stable current-profile component while all remain reachable`() {
        val legacy = AppEntry(packageName = "com.mail", activityName = "Inbox", label = "com.mail")
        val current = app("com.mail", activity = "com.mail.Inbox")
        val work = app("com.mail", activity = "com.mail.Inbox").copy(
            key = AppKey(10, "com.mail", "com.mail.Inbox"),
        )
        val compose = app("com.mail", activity = "com.mail.Compose")

        assertEquals(compose, InstalledAppsRepository.resolve(listOf(work, compose, current), "com.mail"))
        assertEquals(current, InstalledAppsRepository.resolve(listOf(current), current.stableId))
        assertEquals(work, InstalledAppsRepository.resolve(listOf(current, work), work.stableId))
        assertEquals(compose, InstalledAppsRepository.resolve(listOf(current, compose), compose.stableId))
        assertEquals("com.mail", legacy.stableId)
    }
}

