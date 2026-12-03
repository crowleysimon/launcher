package com.crowleysimon.launcher.testing

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.crowleysimon.launcher.notifications.DataStoreNotificationLog
import com.crowleysimon.launcher.notifications.NotificationLog
import com.crowleysimon.launcher.settings.SettingsStore
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking

/**
 * A real SettingsStore over a unique throwaway file (compose/Robolectric tests
 * can exercise actual setting round-trips). Cancel the scope after the test.
 */
fun testSettingsStore(context: Context, scope: CoroutineScope): SettingsStore =
    SettingsStore(
        PreferenceDataStoreFactory.create(scope = scope) {
            context.cacheDir.resolve("test-settings-${UUID.randomUUID()}.preferences_pb")
        },
    )

/** A real log over a unique throwaway file; cancel the scope after the test. */
fun testNotificationLog(context: Context, scope: CoroutineScope): NotificationLog =
    testNotificationLogOn(
        file = context.cacheDir.resolve("test-notification-log-${UUID.randomUUID()}.preferences_pb"),
        scope = scope,
    )

/** A real log over a chosen file (the restart test writes it before the graph). */
fun testNotificationLogOn(file: File, scope: CoroutineScope): NotificationLog =
    DataStoreNotificationLog(
        PreferenceDataStoreFactory.create(scope = scope) { file },
    )
/**
 * Runs a suspend store read or write on a spare thread while the test keeps
 * pumping the Robolectric main looper ([settle], normally
 * `composeRule::waitForIdle`).
 *
 * A plain `runBlocking` in a test body parks the very thread the framework
 * runs on, and a DataStore call made from there can then never be answered:
 * the test hangs for ever rather than failing. A wall-clock deadline does not
 * rescue it either — inside the Robolectric sandbox the clock only moves when
 * the looper idles, so a parked main thread never reaches the deadline, and
 * `System.nanoTime` is shadowed too. Hence: the work goes to another thread,
 * the looper keeps turning, and the bound is a count of real sleeps, so a
 * stall fails the test instead of stalling the build.
 */
fun <T> onStore(settle: () -> Unit, block: suspend () -> T): T {
    val answer = AtomicReference<Result<T>>()
    val done = CountDownLatch(1)
    Thread {
        answer.set(runCatching { runBlocking { block() } })
        done.countDown()
    }.apply { name = "store-call" }.start()
    repeat(STORE_ROUNDS) {
        if (done.await(0, TimeUnit.MILLISECONDS)) return answer.get().getOrThrow()
        settle()
        // Real time, unlike every clock in here: each round has to leave room
        // for the other thread to be scheduled at all.
        Thread.sleep(STORE_ROUND_MILLIS)
    }
    error("the store did not answer after ${STORE_ROUNDS * STORE_ROUND_MILLIS}ms")
}

private const val STORE_ROUNDS = 600
private const val STORE_ROUND_MILLIS = 25L
