package com.crowleysimon.launcher.testing

import android.app.Activity
import android.os.SystemClock
import android.view.KeyEvent

/**
 * Sends a key press through the REAL `Activity.dispatchKeyEvent` path.
 *
 * Returns whether the app CONSUMED the ACTION_DOWN, which is the family's
 * global-key contract: Call and the other global keys are consumed so the
 * platform never acts on them. Ignoring the result is allowed, but a test that
 * *claims* consumption must assert it.
 *
 * Do NOT read this as "the app handled it": `Activity.onKeyDown` reports
 * KEYCODE_BACK consumed for every activity (it starts key tracking), so Back's
 * value is always true whatever the app does. Back's consequence, not its
 * consumption, is what a test can assert.
 */
fun Activity.dispatchKey(keyCode: Int, repeatCount: Int = 0): Boolean {
    val downTime = SystemClock.uptimeMillis()
    val consumed = dispatchKeyEvent(
        KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, repeatCount),
    )
    dispatchKeyEvent(KeyEvent(downTime, downTime, KeyEvent.ACTION_UP, keyCode, repeatCount))
    return consumed
}

/**
 * Sends a key press through the pre-IME stage that `ViewRootImpl` runs before
 * the soft keyboard. An IME such as TT9 consumes any key that survives this
 * stage, so this is the path a hardware digit must be intercepted on.
 *
 * Returns whether the app CONSUMED the ACTION_DOWN before the IME.
 */
fun Activity.dispatchKeyPreIme(keyCode: Int, repeatCount: Int = 0): Boolean {
    val downTime = SystemClock.uptimeMillis()
    val decorView = window.decorView
    val consumed = decorView.dispatchKeyEventPreIme(
        KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, repeatCount),
    )
    decorView.dispatchKeyEventPreIme(
        KeyEvent(downTime, downTime, KeyEvent.ACTION_UP, keyCode, repeatCount),
    )
    return consumed
}

/** Sends one event through the pre-IME stage before the soft keyboard. */
fun Activity.dispatchKeyEventPreIme(event: KeyEvent): Boolean =
    window.decorView.dispatchKeyEventPreIme(event)

/** The press must be consumed, so the platform does not act on it. */
fun assertConsumed(consumed: Boolean, what: String) {
    org.junit.Assert.assertTrue("$what must be consumed", consumed)
}

/**
 * The event stream for a key the user holds down: the initial press, then
 * [repeats] auto-repeat downs whose `repeatCount` climbs from 1, then the
 * release. That is what Android actually delivers, and it is the only way into
 * the repeat path from a test — `dispatchKey` sends a single down/up pair, and
 * Compose's own `performKeyInput` always sends `repeatCount = 0`.
 *
 * The events are returned rather than dispatched in one go on purpose. A burst
 * inside a single UI turn lets every repeat read the same, not-yet-recomposed
 * selection, so a held direction would move the focus exactly once and the
 * test would pass for the wrong reason. Callers should dispatch one event per
 * turn, idling in between, the way a real device delivers them.
 */
fun heldKeyEvents(keyCode: Int, repeats: Int = 3): List<KeyEvent> {
    val downTime = SystemClock.uptimeMillis()
    return buildList {
        add(KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        for (repeat in 1..repeats) {
            add(KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, repeat))
        }
        add(KeyEvent(downTime, downTime, KeyEvent.ACTION_UP, keyCode, repeats))
    }
}
