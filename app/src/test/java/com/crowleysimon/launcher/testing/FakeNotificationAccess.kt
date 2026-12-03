package com.crowleysimon.launcher.testing

import android.content.Intent
import com.crowleysimon.launcher.ui.NotificationAccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Notification access that tests drive. */
class FakeNotificationAccess(initialGranted: Boolean = false) : NotificationAccess {
    companion object {
        const val REQUEST_ACTION = "com.crowleysimon.launcher.test.NOTIFICATION_ACCESS"
    }

    private val _granted = MutableStateFlow(initialGranted)
    override val granted: StateFlow<Boolean> = _granted.asStateFlow()

    /** Null simulates a ROM with no notification-access screen. */
    var intent: Intent? = Intent(REQUEST_ACTION)

    override fun refresh() = Unit

    override fun settingsIntent(): Intent? = intent

    fun setGranted(value: Boolean) {
        _granted.value = value
    }
}
