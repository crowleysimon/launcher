package com.crowleysimon.launcher.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.util.UUID
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
import org.junit.rules.TemporaryFolder

class SettingsStoreTest {
    @get:Rule val temp = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var store: SettingsStore

    @Before
    fun setUp() {
        scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
        val file = File(temp.root, "settings-${UUID.randomUUID()}.preferences_pb")
        store = SettingsStore(
            PreferenceDataStoreFactory.create(scope = scope) { file },
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `defaults are nine empty slots, no hidden apps, unseeded, default hint style`() = runTest {
        assertEquals(List(9) { null }, store.slots.first())
        assertEquals(emptySet<String>(), store.hidden.first())
        assertFalse(store.seeded.first())
        assertEquals(HintBarStyle.DEFAULT, store.hintBarStyle.first())
    }

    @Test
    fun `seed commits the whole grid and the seeded flag in one emission`() = runTest {
        val filled = listOf(
            "com.a.dialer",
            "com.a.messages",
            "com.a.contacts",
            "com.a.camera",
            null,
            null,
            null,
            "com.a.recordings",
            "com.a.soundrecorder",
        )
        val initial = List<String?>(Slots.COUNT) { null }
        assertEquals(initial, store.slots.first())

        val emissions = mutableListOf<List<String?>>()
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
            store.slots.collect { emissions += it }
        }
        runCurrent()

        seedReflectively(store, filled)
        runCurrent()
        collector.cancel()

        assertEquals(filled, store.slots.first())
        assertTrue(store.seeded.first())
        assertTrue("the fully seeded grid must be emitted", filled in emissions)
        emissions.forEach { slots ->
            assertTrue(
                "seeding must not emit a mixed grid: $slots",
                slots == initial || slots == filled,
            )
        }
    }

    /**
     * Calls the new suspend seed entry point without naming it, so the rest of
     * the suite still compiles when the proof reverts production for red.
     */
    private suspend fun seedReflectively(store: SettingsStore, filled: List<String?>) {
        val method = SettingsStore::class.java.methods.firstOrNull {
            it.name == "seed" && it.parameterCount == 2
        } ?: error("SettingsStore.seed is missing")
        suspendCoroutine<Unit> { continuation ->
            try {
                val result = method.invoke(store, filled, continuation)
                if (result !== COROUTINE_SUSPENDED) continuation.resume(Unit)
            } catch (exception: InvocationTargetException) {
                continuation.resumeWithException(exception.targetException)
            }
        }
    }

    @Test
    fun `assignSlot pins an app`() = runTest {
        store.assignSlot(index = 2, packageName = "com.a.phone")

        val slots = store.slots.first()
        assertEquals("com.a.phone", slots[2])
        assertEquals(1, slots.count { it == "com.a.phone" })
    }

    @Test
    fun `assignSlot moves a pin already held elsewhere`() = runTest {
        store.assignSlot(index = 2, packageName = "com.a.phone")
        store.assignSlot(index = 5, packageName = "com.a.phone")

        val slots = store.slots.first()
        assertEquals(null, slots[2])
        assertEquals("com.a.phone", slots[5])
        assertEquals(1, slots.count { it == "com.a.phone" })
    }

    @Test
    fun `clearSlot empties only that slot`() = runTest {
        store.assignSlot(index = 0, packageName = "com.a.phone")
        store.assignSlot(index = 1, packageName = "com.a.maps")

        store.clearSlot(0)

        val slots = store.slots.first()
        assertEquals(null, slots[0])
        assertEquals("com.a.maps", slots[1])
    }

    @Test
    fun `hide and unhide round-trip`() = runTest {
        store.hide("com.a.calendar")
        assertEquals(setOf("com.a.calendar"), store.hidden.first())

        store.unhide("com.a.calendar")
        assertEquals(emptySet<String>(), store.hidden.first())
    }

    @Test
    fun `filtered set defaults empty and round-trips`() = runTest {
        assertEquals(emptySet<String>(), store.filtered.first())

        store.filter("com.a.chat")
        assertEquals(setOf("com.a.chat"), store.filtered.first())

        store.unfilter("com.a.chat")
        assertEquals(emptySet<String>(), store.filtered.first())
    }

    @Test
    fun `filter is idempotent`() = runTest {
        store.filter("com.a.chat")
        store.filter("com.a.chat")
        assertEquals(setOf("com.a.chat"), store.filtered.first())
    }

    @Test
    fun `toggleFilter flips membership`() = runTest {
        store.toggleFilter("com.a.chat")
        assertEquals(setOf("com.a.chat"), store.filtered.first())

        store.toggleFilter("com.a.chat")
        assertEquals(emptySet<String>(), store.filtered.first())
    }

    @Test
    fun `two concurrent toggles net out`() = runTest {
        coroutineScope {
            launch { store.toggleFilter("com.a.chat") }
            launch { store.toggleFilter("com.a.chat") }
        }

        assertEquals(emptySet<String>(), store.filtered.first())
    }

    @Test
    fun `markSeeded flips once and stays`() = runTest {
        assertFalse(store.seeded.first())
        store.markSeeded()
        assertTrue(store.seeded.first())
    }

    @Test
    fun `hint bar style round-trips`() = runTest {
        store.setHintBarStyle(HintBarStyle.COMPACT)
        assertEquals(HintBarStyle.COMPACT, store.hintBarStyle.first())
    }

    @Test
    fun `wallpaper dim defaults to 55 percent and round-trips`() = runTest {
        assertEquals(WallpaperDims.DEFAULT, store.wallpaperDim.first(), 0.0001f)

        store.setWallpaperDim(0.2f)
        assertEquals(0.2f, store.wallpaperDim.first(), 0.0001f)
    }
}
