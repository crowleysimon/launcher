package com.crowleysimon.launcher.testing

import android.content.Intent
import com.crowleysimon.launcher.ui.HomeRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A role that tests drive. [initialHeld] is read when the fake is constructed
 * (per Hilt graph), so a test class can set it in an instance initializer —
 * before the compose rule launches the activity.
 */
class FakeHomeRole(initialHeld: Boolean = true) : HomeRole {
    companion object {
        const val REQUEST_ACTION = "com.crowleysimon.launcher.test.HOME_REQUEST"

        /** Read at construction time by the test graph. */
        var initialHeld: Boolean = true
    }

    private val _held = MutableStateFlow(initialHeld)
    override val held: StateFlow<Boolean> = _held.asStateFlow()

    /** False simulates a ROM where the home role does not exist. */
    var canRequest = true

    /** Null simulates a ROM without a role-request dialog. */
    var intent: Intent? = Intent(REQUEST_ACTION)

    var requestCount = 0
        private set

    override fun refresh() = Unit

    override fun canRequest(): Boolean = canRequest

    override fun requestIntent(): Intent? {
        requestCount++
        return intent
    }

    fun setHeld(value: Boolean) {
        _held.value = value
    }
}
