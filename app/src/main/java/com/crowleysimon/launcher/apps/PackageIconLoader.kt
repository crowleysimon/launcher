package com.crowleysimon.launcher.apps

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
    suspend fun icon(packageName: String, versionCode: Long): ImageBitmap?
}

/** Raw drawable lookup, split out so the cache logic is testable without a device. */
interface AppIconSource {
    fun drawable(packageName: String): Drawable?
}

@Singleton
class PackageManagerIconSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppIconSource {
    override fun drawable(packageName: String): Drawable? =
        runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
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

    override suspend fun icon(packageName: String, versionCode: Long): ImageBitmap? {
        val key = "$packageName@$versionCode"
        cache.get(key)?.let { return it }

        return withContext(io) {
            permits.withPermit {
                cache.get(key) ?: source.drawable(packageName)
                    ?.toBitmap(width = ICON_PX, height = ICON_PX)
                    ?.asImageBitmap()
                    ?.also { cache.put(key, it) }
            }
        }
    }

    private companion object {
        const val CACHE_KB = 4 * 1024
        const val MAX_PARALLEL_LOADS = 4
        const val ICON_PX = 96
    }
}
