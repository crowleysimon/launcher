package com.crowleysimon.launcher.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import com.crowleysimon.launcher.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * The real catalogue: every launched activity resolves through the `<queries>`
 * declaration, no permission needed.
 */
@Singleton
class PackageManagerSource @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PackageSource {
    override val changes: Flow<Unit> = PackageChangeMonitor.events

    override suspend fun query(): List<AppEntry> = withContext(io) {
        val packageManager = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager
            .queryIntentActivities(launcherIntent, 0)
            .mapNotNull { resolveInfo -> toEntry(packageManager, resolveInfo) }
            .filterNot { it.packageName == context.packageName }
            .distinctBy { it.packageName }
    }

    private fun toEntry(packageManager: PackageManager, resolveInfo: ResolveInfo): AppEntry? {
        val activity = resolveInfo.activityInfo ?: return null
        val app = activity.applicationInfo ?: return null
        val packageName = activity.packageName ?: return null
        val activityName = activity.name ?: return null
        val label = app.loadLabel(packageManager).toString().takeIf { it.isNotBlank() } ?: packageName
        val versionCode = runCatching {
            packageManager.getPackageInfo(packageName, 0).longVersionCode
        }.getOrDefault(0L)
        val launchIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(packageName, activityName))

        return AppEntry(
            packageName = packageName,
            activityName = activityName,
            label = label,
            versionCode = versionCode,
            isSystem = app.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            launchIntent = launchIntent,
        )
    }
}
