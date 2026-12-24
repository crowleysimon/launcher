package com.crowleysimon.launcher.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.crowleysimon.family.ui.prefs.FamilyThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The grid and its one-time seed mark, read from the same preferences snapshot. */
data class SeedState(
    val slots: List<String?>,
    val seeded: Boolean,
)

/**
 * The one settings store. One Flow + one setter per key; defaults live in the
 * companion. Constructor-testable; no Android Context.
 */
class SettingsStore(private val prefs: DataStore<Preferences>) {

    val seedState: Flow<SeedState> = prefs.data.map { stored ->
        SeedState(
            slots = List(Slots.COUNT) { index -> stored[slotKey(index)] },
            seeded = stored[SEEDED_KEY] ?: false,
        )
    }

    val slots: Flow<List<String?>> = seedState.map { it.slots }

    suspend fun assignSlot(index: Int, packageName: String) {
        require(index in 0 until Slots.COUNT) { "slot index out of range: $index" }
        prefs.edit { stored ->
            // An app can only hold one slot; move it rather than duplicating it.
            for (i in 0 until Slots.COUNT) {
                if (stored[slotKey(i)] == packageName) stored.remove(slotKey(i))
            }
            stored[slotKey(index)] = packageName
        }
    }

    /** Lazily upgrades package-only pins without clearing missing/uninstalled assignments. */
    suspend fun migrateSlots(resolve: (String) -> String) {
        prefs.edit { stored ->
            for (index in 0 until Slots.COUNT) {
                val key = slotKey(index)
                stored[key]?.let { current ->
                    val migrated = resolve(current)
                    if (migrated != current) stored[key] = migrated
                }
            }
        }
    }

    suspend fun clearSlot(index: Int) {
        require(index in 0 until Slots.COUNT) { "slot index out of range: $index" }
        prefs.edit { stored -> stored.remove(slotKey(index)) }
    }

    val hidden: Flow<Set<String>> = prefs.data.map { stored ->
        stored[HIDDEN_KEY] ?: emptySet()
    }

    suspend fun hide(packageName: String) {
        prefs.edit { stored ->
            stored[HIDDEN_KEY] = (stored[HIDDEN_KEY] ?: emptySet()) + packageName
        }
    }

    suspend fun unhide(packageName: String) {
        prefs.edit { stored ->
            stored[HIDDEN_KEY] = (stored[HIDDEN_KEY] ?: emptySet()) - packageName
        }
    }

    val filtered: Flow<Set<String>> = prefs.data.map { stored ->
        stored[FILTERED_KEY] ?: emptySet()
    }

    suspend fun filter(packageName: String) {
        prefs.edit { stored ->
            stored[FILTERED_KEY] = (stored[FILTERED_KEY] ?: emptySet()) + packageName
        }
    }

    suspend fun unfilter(packageName: String) {
        prefs.edit { stored ->
            stored[FILTERED_KEY] = (stored[FILTERED_KEY] ?: emptySet()) - packageName
        }
    }

    /** One atomic edit so two rapid toggles cannot both read the same old value. */
    suspend fun toggleFilter(packageName: String) {
        prefs.edit { stored ->
            val current = stored[FILTERED_KEY] ?: emptySet()
            stored[FILTERED_KEY] = if (packageName in current) {
                current - packageName
            } else {
                current + packageName
            }
        }
    }

    val seeded: Flow<Boolean> = seedState.map { it.seeded }

    /** Writes the complete first-run grid and its mark in one DataStore edit. */
    suspend fun seed(filled: List<String?>) {
        requireFilled(filled)
        prefs.edit { stored ->
            writeSlots(stored, filled)
            stored[SEEDED_KEY] = true
        }
    }

    /**
     * Seeds from [filled], but keeps any slot the user changed from [before]
     * while the seed was being prepared. The merge and mark are one edit.
     */
    suspend fun seed(filled: List<String?>, before: List<String?>) {
        requireFilled(filled)
        require(before.size == Slots.COUNT) {
            "expected ${Slots.COUNT} previous slots, got ${before.size}"
        }
        prefs.edit { stored ->
            val current = List(Slots.COUNT) { index -> stored[slotKey(index)] }
            val changed = BooleanArray(Slots.COUNT) { index ->
                current[index] != before[index]
            }
            val merged = List(Slots.COUNT) { index ->
                if (changed[index]) current[index] else filled[index]
            }.toMutableList()
            val used = current.filterIndexed { index, _ -> changed[index] }
                .filterNotNull()
                .toMutableSet()

            for (index in 0 until Slots.COUNT) {
                if (changed[index]) continue
                val packageName = filled[index]
                if (packageName == null || !used.add(packageName)) {
                    merged[index] = null
                }
            }

            writeSlots(stored, merged)
            stored[SEEDED_KEY] = true
        }
    }

    private fun requireFilled(filled: List<String?>) {
        require(filled.size == Slots.COUNT) {
            "expected ${Slots.COUNT} slots, got ${filled.size}"
        }
    }

    private fun writeSlots(stored: MutablePreferences, slots: List<String?>) {
        slots.forEachIndexed { index, packageName ->
            if (packageName == null) {
                stored.remove(slotKey(index))
            } else {
                stored[slotKey(index)] = packageName
            }
        }
    }

    suspend fun markSeeded() {
        prefs.edit { stored -> stored[SEEDED_KEY] = true }
    }

    /** Local hint bar override, or `null` when following the family default. */
    val hintBarStyleOverride: Flow<HintBarStyle?> = prefs.data.map { stored ->
        stored[HINT_BAR_STYLE_KEY]?.let { name ->
            HintBarStyle.entries.firstOrNull { it.name == name }
        }
    }

    val hintBarStyle: Flow<HintBarStyle> = hintBarStyleOverride.map { it ?: HintBarStyle.DEFAULT }

    suspend fun setHintBarStyle(style: HintBarStyle) {
        prefs.edit { stored -> stored[HINT_BAR_STYLE_KEY] = style.name }
    }

    suspend fun clearHintBarStyle() {
        prefs.edit { stored -> stored.remove(HINT_BAR_STYLE_KEY) }
    }

    /** Local theme override, or `null` when following the family default. */
    val themeModeOverride: Flow<FamilyThemeMode?> = prefs.data.map { stored ->
        stored[THEME_MODE_KEY]?.let(FamilyThemeMode::parseOrNull)
    }

    suspend fun setThemeMode(mode: FamilyThemeMode) {
        prefs.edit { stored -> stored[THEME_MODE_KEY] = mode.name }
    }

    suspend fun clearThemeMode() {
        prefs.edit { stored -> stored.remove(THEME_MODE_KEY) }
    }

    val wallpaperDim: Flow<Float> = prefs.data.map { stored ->
        stored[WALLPAPER_DIM_KEY] ?: WallpaperDims.DEFAULT
    }

    suspend fun setWallpaperDim(fraction: Float) {
        prefs.edit { stored -> stored[WALLPAPER_DIM_KEY] = fraction }
    }

    val iconShape: Flow<IconShape> = prefs.data.map { stored ->
        IconShape.parseOrNull(stored[ICON_SHAPE_KEY]) ?: IconShape.DEFAULT
    }

    suspend fun setIconShape(shape: IconShape) {
        prefs.edit { stored -> stored[ICON_SHAPE_KEY] = shape.name }
    }

    /** Custom app names, keyed by package; absent packages use the installed name. */
    val labels: Flow<Map<String, String>> = prefs.data.map { stored ->
        stored.asMap()
            .mapKeys { (key, _) -> key.name }
            .filterKeys { it.startsWith(LABEL_PREFIX) }
            .mapNotNull { (name, value) ->
                (value as? String)?.let { name.removePrefix(LABEL_PREFIX) to it }
            }
            .toMap()
    }

    suspend fun setLabel(packageName: String, label: String) {
        prefs.edit { stored ->
            stored[stringPreferencesKey(LABEL_PREFIX + packageName)] = label
        }
    }

    suspend fun clearLabel(packageName: String) {
        prefs.edit { stored ->
            stored.remove(stringPreferencesKey(LABEL_PREFIX + packageName))
        }
    }

    companion object {
        const val LABEL_PREFIX = "label_"

        fun slotKey(index: Int) = stringPreferencesKey("slot_${index + 1}")

        val HIDDEN_KEY = stringSetPreferencesKey("hidden")
        val FILTERED_KEY = stringSetPreferencesKey("filtered")
        val SEEDED_KEY = booleanPreferencesKey("seeded")
        val HINT_BAR_STYLE_KEY = stringPreferencesKey("hint_bar_style")
        val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        val WALLPAPER_DIM_KEY = floatPreferencesKey("wallpaper_dim")
        val ICON_SHAPE_KEY = stringPreferencesKey("icon_shape")
    }
}
