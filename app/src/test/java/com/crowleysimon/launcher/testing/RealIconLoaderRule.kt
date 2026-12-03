package com.crowleysimon.launcher.testing

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppIconSource
import com.crowleysimon.launcher.apps.PackageIconLoader
import kotlinx.coroutines.Dispatchers
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Shadows.shadowOf

/**
 * Swaps the icon seam for the production [PackageIconLoader] over the real
 * PackageManager (wrapped only to count source lookups, which is how the cache
 * is observed). [iconPackages] get an icon in Robolectric's PackageManager
 * before the graph builds, so the real source can decode one. Ordered before
 * the Hilt rule, which is when the graph resolves the binding.
 */
class RealIconLoaderRule(
    private val iconPackages: List<String> = emptyList(),
) : TestRule {
    var lookups = 0
        private set

    /** Source lookups per package; null results are not cached, so this is the cache observable. */
    val lookupsByPackage = mutableMapOf<String, Int>()

    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val context = ApplicationProvider.getApplicationContext<Context>()
            iconPackages.forEach { packageName ->
                shadowOf(context.packageManager).setApplicationIcon(
                    packageName,
                    ColorDrawable(0xFF3366CC.toInt()),
                )
            }
            TestDoubles.iconLoader = PackageIconLoader(
                source = object : AppIconSource {
                    override fun drawable(packageName: String): Drawable? {
                        lookups++
                        lookupsByPackage[packageName] = (lookupsByPackage[packageName] ?: 0) + 1
                        return runCatching {
                            context.packageManager.getApplicationIcon(packageName)
                        }.getOrNull()
                    }
                },
                io = Dispatchers.IO,
            )
            try {
                base.evaluate()
            } finally {
                TestDoubles.iconLoader = FakeIconLoader()
            }
        }
    }
}
