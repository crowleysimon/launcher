package com.crowleysimon.launcher.ui

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.crowleysimon.launcher.notifications.FilteredNotificationListenerService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The notification-access special grant, with a fake seam for tests. */
interface NotificationAccess {
    val granted: StateFlow<Boolean>

    fun isGranted(): Boolean = granted.value

    /** Re-read the live grant state (call on resume). */
    fun refresh()

    /** The best system screen for granting/revoking access, or null when none resolves. */
    fun settingsIntent(): Intent?
}

@Singleton
class AndroidNotificationAccess @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificationAccess {
    private val component = ComponentName(context, FilteredNotificationListenerService::class.java)
    private val _granted = MutableStateFlow(false)
    override val granted: StateFlow<Boolean> = _granted.asStateFlow()

    override fun refresh() {
        val manager = context.getSystemService(NotificationManager::class.java)
        _granted.value = manager?.isNotificationListenerAccessGranted(component) == true
    }

    override fun settingsIntent(): Intent? {
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                component.flattenToString(),
            )
        if (context.packageManager.resolveActivity(detail, 0) != null) return detail

        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).takeIf {
            context.packageManager.resolveActivity(it, 0) != null
        }
    }
}
