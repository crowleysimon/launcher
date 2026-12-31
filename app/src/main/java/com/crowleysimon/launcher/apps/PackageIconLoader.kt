package com.crowleysimon.launcher.apps

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.ShortcutQuery
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import com.crowleysimon.launcher.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** The icon seam: a fake returns null in tests so tiles draw monograms. */
interface IconLoader {
    suspend fun icon(entry: AppEntry): ImageBitmap?

    suspend fun icon(packageName: String, versionCode: Long): ImageBitmap? =
        icon(AppEntry(packageName, "$packageName.MainActivity", packageName, versionCode = versionCode))
}

/** Raw drawable lookup, split out so cache logic is testable without a device. */
interface AppIconSource {
    fun drawable(packageName: String): Drawable?
    fun drawable(key: AppKey): Drawable? = drawable(key.packageName)
}

@Singleton
class PackageManagerIconSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppIconSource {
    override fun drawable(packageName: String): Drawable? =
        runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()

    override fun drawable(key: AppKey): Drawable? {
        val density = context.resources.displayMetrics.densityDpi
        val apps = context.getSystemService(LauncherApps::class.java) ?: return drawable(key.packageName)
        return runCatching {
            val shortcutId = key.shortcutId
            if (shortcutId != null) {
                val query = ShortcutQuery().apply {
                    setPackage(key.packageName)
                    setQueryFlags(
                        ShortcutQuery.FLAG_MATCH_DYNAMIC or
                            ShortcutQuery.FLAG_MATCH_MANIFEST or
                            ShortcutQuery.FLAG_MATCH_PINNED,
                    )
                }
                apps.getShortcuts(query, key.user)?.firstOrNull { it.id == shortcutId }
                    ?.let { apps.getShortcutIconDrawable(it, density) }
            } else {
                apps.getActivityList(key.packageName, key.user)
                    ?.firstOrNull { it.componentName.className == key.activityName }
                    ?.getBadgedIcon(density)
                    ?: context.packageManager.getActivityIcon(
                        ComponentName(key.packageName, key.activityName),
                    )
            }
        }.getOrNull() ?: drawable(key.packageName)
    }
}

/**
 * Decodes app icons on IO into a bounded LRU. Loads are capped at four at a
 * time so a slow CPU never stalls on a burst of icon work; nothing persists.
 */
@Singleton
class PackageIconLoader @Inject constructor(
    private val source: AppIconSource,
    @IoDispatcher private val io: CoroutineDispatcher,
) : IconLoader {
    private val cache = object : LruCache<String, ImageBitmap>(CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            max(1, value.width * value.height * 4 / 1024)
    }
    private val permits = Semaphore(permits = MAX_PARALLEL_LOADS)

    override suspend fun icon(entry: AppEntry): ImageBitmap? {
        val key = "${entry.stableId}@${entry.versionCode}:${entry.lastUpdateTime}:${entry.iconRevision}"
        cache.get(key)?.let { return it }

        return withContext(io) {
            permits.withPermit {
                cache.get(key) ?: source.drawable(entry.key)
                    ?.renderFullBleed(ICON_PX)
                    ?.asImageBitmap()
                    ?.also { cache.put(key, it) }
            }
        }
    }

    /**
     * Renders [AdaptiveIconDrawable] background + foreground layers unmasked so
     * Compose can clip them to any user-selected [com.crowleysimon.launcher.settings.IconShape]
     * without transparent corner cutouts left over from the ROM's default mask.
     */
    private fun Drawable.renderFullBleed(sizePx: Int): Bitmap {
        if (this !is AdaptiveIconDrawable) {
            return toBitmap(width = sizePx, height = sizePx)
        }
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        // Adaptive icon layers are 108dp for a 72dp viewport (18dp bleed per side = 0.25 * viewport).
        val bleed = sizePx / 4
        val left = -bleed
        val top = -bleed
        val right = sizePx + bleed
        val bottom = sizePx + bleed
        background?.let { bg ->
            bg.setBounds(left, top, right, bottom)
            bg.draw(canvas)
        }
        foreground?.let { fg ->
            fg.setBounds(left, top, right, bottom)
            fg.draw(canvas)
        }
        return bitmap
    }

    private companion object {
        const val CACHE_KB = 4 * 1024
        const val MAX_PARALLEL_LOADS = 4
        const val ICON_PX = 96
    }
}
