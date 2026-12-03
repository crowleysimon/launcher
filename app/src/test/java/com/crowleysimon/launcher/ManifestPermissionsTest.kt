package com.crowleysimon.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Install-time permissions the manifest must declare for system flows to work:
 * the package installer's uninstall flow refuses a caller without
 * [Manifest.permission.REQUEST_DELETE_PACKAGES] (observed on Android 17; the
 * docs make the same requirement for uninstall intents).
 */
@RunWith(RobolectricTestRunner::class)
class ManifestPermissionsTest {
    @Test
    fun `the app may ask the system to delete a package`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        )

        assertTrue(
            info.requestedPermissions?.contains(Manifest.permission.REQUEST_DELETE_PACKAGES) == true,
        )
    }
}
