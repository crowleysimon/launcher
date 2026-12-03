package com.crowleysimon.launcher.settings

import android.content.Context
import com.crowleysimon.family.ui.prefs.FamilyPreferences
import com.crowleysimon.family.ui.prefs.FamilyPreferencesClient
import com.crowleysimon.family.ui.prefs.FamilyThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Observes shared family appearance defaults from the Settings app.
 * Emits `null` whenever Settings is not installed or unavailable.
 */
interface FamilyPreferencesSource {
    val preferences: Flow<FamilyPreferences?>
}

object EmptyFamilyPreferencesSource : FamilyPreferencesSource {
    override val preferences: Flow<FamilyPreferences?> = flowOf(null)
}

@Singleton
class AndroidFamilyPreferencesSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : FamilyPreferencesSource {
    override val preferences: Flow<FamilyPreferences?> = FamilyPreferencesClient.observe(context)
}

fun resolveHintBarStyle(
    localOverride: HintBarStyle?,
    family: FamilyPreferences?,
): HintBarStyle =
    localOverride
        ?: family?.hintBarStyle?.let(HintBarStyle::fromFamily)
        ?: HintBarStyle.DEFAULT

fun resolveThemeMode(
    localOverride: FamilyThemeMode?,
    family: FamilyPreferences?,
): FamilyThemeMode =
    localOverride
        ?: family?.themeMode
        ?: FamilyThemeMode.SYSTEM
