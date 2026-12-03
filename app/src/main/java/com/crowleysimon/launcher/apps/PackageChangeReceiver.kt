package com.crowleysimon.launcher.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Manifest receiver: package installs/removals/changes and locale changes refresh the catalogue. */
class PackageChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_PACKAGE_ADDED,
            Intent.ACTION_PACKAGE_REMOVED,
            Intent.ACTION_PACKAGE_CHANGED,
            Intent.ACTION_PACKAGE_REPLACED,
            Intent.ACTION_LOCALE_CHANGED,
            -> PackageChangeMonitor.notifyChange()
        }
    }
}
