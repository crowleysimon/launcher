package com.crowleysimon.launcher.status

import com.crowleysimon.family.ui.status.FamilyStatusContract
import java.util.Locale

data class WeatherStatus(
    val text: String? = null,
    val tempLabel: String? = null,
    val nextRainLabel: String? = null,
    val updatedAtMs: Long? = null,
)

data class ClockStatus(
    val text: String? = null,
    val kind: String? = null,
    val targetEpochMs: Long? = null,
    val label: String? = null,
)

data class NotesStatus(
    val text: String? = null,
    val dueEpochMs: Long? = null,
    val title: String? = null,
)

data class GlanceStatusSnapshot(
    val weather: WeatherStatus? = null,
    val clock: ClockStatus? = null,
    val notes: NotesStatus? = null,
)

/**
 * Pure formatter for the Home glanceable status strip.
 * Joins non-blank segments in order `Weather · Clock · Notes`, or returns `null`
 * when all three sources are empty or expired.
 */
object GlanceStatusFormatter {

    const val SEPARATOR = " · "

    fun format(snapshot: GlanceStatusSnapshot, nowEpochMs: Long): String? {
        val segments = listOfNotNull(
            formatWeather(snapshot.weather),
            formatClock(snapshot.clock, nowEpochMs),
            formatNotes(snapshot.notes),
        )
        return segments.takeIf { it.isNotEmpty() }?.joinToString(SEPARATOR)
    }

    internal fun formatWeather(weather: WeatherStatus?): String? {
        if (weather == null) return null
        weather.text?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val parts = listOfNotNull(
            weather.tempLabel?.trim()?.takeIf { it.isNotEmpty() },
            weather.nextRainLabel?.trim()?.takeIf { it.isNotEmpty() },
        )
        return parts.takeIf { it.isNotEmpty() }?.joinToString(SEPARATOR)
    }

    internal fun formatClock(clock: ClockStatus?, nowEpochMs: Long): String? {
        if (clock == null) return null
        if (clock.kind.equals(FamilyStatusContract.Clock.KIND_TIMER, ignoreCase = true)) {
            val targetMs = clock.targetEpochMs
            if (targetMs != null) {
                val remainingMs = targetMs - nowEpochMs
                if (remainingMs <= 0L) return null
                val prefix = clock.label?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_TIMER_PREFIX
                return "$prefix ${formatRemaining(remainingMs)}"
            }
            return clock.text?.trim()?.takeIf { it.isNotEmpty() }
        }
        return clock.text?.trim()?.takeIf { it.isNotEmpty() }
            ?: clock.label?.trim()?.takeIf { it.isNotEmpty() }
    }

    internal fun formatNotes(notes: NotesStatus?): String? {
        if (notes == null) return null
        return notes.text?.trim()?.takeIf { it.isNotEmpty() }
            ?: notes.title?.trim()?.takeIf { it.isNotEmpty() }
    }

    internal fun formatRemaining(remainingMs: Long): String {
        val totalSeconds = (remainingMs + 999L) / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    private const val DEFAULT_TIMER_PREFIX = "Timer"
}
