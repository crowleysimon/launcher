package com.crowleysimon.launcher.testing

import androidx.compose.ui.graphics.ImageBitmap
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.IconLoader

/** Null icons everywhere: tiles and rows draw monograms in tests. */
class FakeIconLoader : IconLoader {
    override suspend fun icon(entry: AppEntry): ImageBitmap? = null
}
