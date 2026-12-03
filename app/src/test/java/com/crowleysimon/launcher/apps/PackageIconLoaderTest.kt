package com.crowleysimon.launcher.apps

import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PackageIconLoaderTest {
    private var lookups = 0

    private fun loader(drawable: Drawable?) = PackageIconLoader(
        source = object : AppIconSource {
            override fun drawable(packageName: String): Drawable? {
                lookups++
                return drawable
            }
        },
        io = UnconfinedTestDispatcher(),
    )

    @Test
    fun `loads an icon through the source`() = runTest {
        val bitmap = loader(ColorDrawable(0xFF00FF00.toInt())).icon("com.a.phone", versionCode = 1L)
        assertNotNull(bitmap)
        assertEquals(1, lookups)
    }

    @Test
    fun `a missing icon yields null`() = runTest {
        assertNull(loader(drawable = null).icon("com.a.phone", versionCode = 1L))
    }

    @Test
    fun `a second request hits the cache`() = runTest {
        val loader = loader(ColorDrawable(0xFF00FF00.toInt()))
        val first = loader.icon("com.a.phone", versionCode = 1L)
        val second = loader.icon("com.a.phone", versionCode = 1L)

        assertSame(first, second)
        assertEquals(1, lookups)
    }

    @Test
    fun `a new version code bypasses the old cache entry`() = runTest {
        val loader = loader(ColorDrawable(0xFF00FF00.toInt()))
        loader.icon("com.a.phone", versionCode = 1L)
        loader.icon("com.a.phone", versionCode = 2L)

        assertEquals(2, lookups)
    }
}
