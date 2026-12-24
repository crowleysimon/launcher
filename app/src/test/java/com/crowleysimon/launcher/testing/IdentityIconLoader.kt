package com.crowleysimon.launcher.testing

import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppIconSource
import com.crowleysimon.launcher.apps.AppKey

/** Drawables keyed by whole identity; the production PackageIconLoader supplies the real cache. */

internal class IdentityIconSource : AppIconSource {
    private val colors = mutableMapOf<String, Int>()
    val requests = mutableListOf<String>()

    fun put(entry: AppEntry, color: Int) {
        colors[entry.stableId] = color
    }

    override fun drawable(packageName: String): Drawable? = null // Preserve legitimate no-icon legacy fakes.

    override fun drawable(key: AppKey): Drawable? {
        requests += key.persistedId
        val color = colors[key.persistedId] ?: return null // Unregistered unrelated fixtures use monograms.
        return ColorDrawable(color)
    }
}

internal fun identityEntry(
    profile: Long?,
    component: String,
    shortcutId: String? = null,
    versionCode: Long = 7,
): AppEntry = AppEntry(
    packageName = "com.identity.chat",
    activityName = component,
    label = component.substringAfterLast('.'),
    versionCode = versionCode,
    isSystem = false,
    key = AppKey(profile, "com.identity.chat", component, shortcutId),
    launchIntent = Intent().setClassName(
        "com.identity.chat",
        ComponentName.createRelative("com.identity.chat", component).className,
    ),
)

internal fun ImageBitmap.color(): Int = asAndroidBitmap().getPixel(0, 0)

internal val identityColors = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW)
