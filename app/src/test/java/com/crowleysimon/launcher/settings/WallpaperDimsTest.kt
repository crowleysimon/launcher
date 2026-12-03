package com.crowleysimon.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperDimsTest {
    @Test
    fun `stepping up walks the presets`() {
        assertEquals(0.7f, WallpaperDims.step(0.55f, 1), 0.0001f)
    }

    @Test
    fun `stepping down wraps from none to the most dimmed`() {
        assertEquals(0.85f, WallpaperDims.step(0f, -1), 0.0001f)
    }

    @Test
    fun `stepping up from the most dimmed wraps to no dim`() {
        assertEquals(0f, WallpaperDims.step(0.85f, 1), 0.0001f)
    }

    @Test
    fun `an unknown stored value snaps to the nearest preset first`() {
        assertEquals(0.7f, WallpaperDims.step(0.62f, 1), 0.0001f)
    }

    @Test
    fun `the default is a preset`() {
        assertEquals(true, WallpaperDims.DEFAULT in WallpaperDims.PRESETS)
    }
}
