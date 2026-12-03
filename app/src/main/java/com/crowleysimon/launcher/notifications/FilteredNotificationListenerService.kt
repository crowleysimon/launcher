package com.crowleysimon.launcher.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.crowleysimon.launcher.di.ApplicationScope
import com.crowleysimon.launcher.settings.SettingsStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Thin framework adapter: maps posts to [PostedNotification] and forwards them to
 * the handler. Collecting the filter set also sweeps notifications that are
 * already showing when a package becomes filtered.
 */
@AndroidEntryPoint
class FilteredNotificationListenerService : NotificationListenerService() {
    @Inject lateinit var settings: SettingsStore
    @Inject lateinit var log: NotificationLog
    @Inject lateinit var openTargets: NotificationOpenTargets

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var handler: FilteredNotificationHandler

    override fun onCreate() {
        super.onCreate()
        handler = FilteredNotificationHandler(packageName, log, openTargets, applicationScope)
        serviceScope.launch {
            // DataStore re-emits on unrelated settings writes; only filter changes matter.
            settings.filtered.distinctUntilChanged().collect { packages ->
                handler.setFiltered(packages)
                handler.sweep(activeNotifications = ::activePostedNotifications, cancel = ::cancel)
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Deterministic immediate sweep, independent of the collector's first emission.
        serviceScope.launch {
            handler.setFiltered(settings.filtered.first())
            handler.sweep(activeNotifications = ::activePostedNotifications, cancel = ::cancel)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Cheap reject before extracting title/text for the common unfiltered post.
        if (!handler.canFilter(sbn.packageName, sbn.isClearable)) return
        handler.onPosted(
            PostedNotification.from(
                key = sbn.key,
                packageName = sbn.packageName,
                notification = sbn.notification,
                postedAt = sbn.postTime,
                isClearable = sbn.isClearable,
            ),
            ::cancel,
        )
    }

    private fun cancel(key: String) {
        runCatching { cancelNotification(key) }
    }

    private fun activePostedNotifications(): List<PostedNotification> =
        runCatching {
            activeNotifications.orEmpty().map { sbn ->
                PostedNotification.from(
                    key = sbn.key,
                    packageName = sbn.packageName,
                    notification = sbn.notification,
                    postedAt = sbn.postTime,
                    isClearable = sbn.isClearable,
                )
            }
        }.getOrDefault(emptyList())
}
