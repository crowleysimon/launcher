package com.crowleysimon.launcher.status

import com.crowleysimon.family.ui.status.FamilyStatusContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GlanceStatusFormatterTest {

    @Test
    fun `returns null when all three sources are absent or empty`() {
        assertNull(GlanceStatusFormatter.format(GlanceStatusSnapshot(), nowEpochMs = 1_000L))
        assertNull(
            GlanceStatusFormatter.format(
                GlanceStatusSnapshot(
                    weather = WeatherStatus(text = "   "),
                    clock = ClockStatus(text = ""),
                    notes = NotesStatus(text = null, title = " "),
                ),
                nowEpochMs = 1_000L,
            ),
        )
    }

    @Test
    fun `joins weather clock and notes in canonical order`() {
        val now = 10_000L
        val snapshot = GlanceStatusSnapshot(
            weather = WeatherStatus(text = "18° · Rain 15:00"),
            clock = ClockStatus(
                kind = FamilyStatusContract.Clock.KIND_TIMER,
                targetEpochMs = now + 270_000L, // 4m 30s
            ),
            notes = NotesStatus(text = "Call vet 14:00"),
        )

        assertEquals(
            "18° · Rain 15:00 · Timer 04:30 · Call vet 14:00",
            GlanceStatusFormatter.format(snapshot, nowEpochMs = now),
        )
    }

    @Test
    fun `drops expired timer while keeping other segments`() {
        val now = 50_000L
        val snapshot = GlanceStatusSnapshot(
            weather = WeatherStatus(text = "21°"),
            clock = ClockStatus(
                text = "Timer 00:00",
                kind = FamilyStatusContract.Clock.KIND_TIMER,
                targetEpochMs = now - 1_000L,
            ),
            notes = NotesStatus(text = "Pick up keys"),
        )

        assertEquals(
            "21° · Pick up keys",
            GlanceStatusFormatter.format(snapshot, nowEpochMs = now),
        )
    }

    @Test
    fun `formats hour-plus timer and custom timer label`() {
        val now = 0L
        val snapshot = GlanceStatusSnapshot(
            clock = ClockStatus(
                kind = FamilyStatusContract.Clock.KIND_TIMER,
                targetEpochMs = 3_665_000L, // 1:01:05
                label = "Roast",
            ),
        )

        assertEquals("Roast 1:01:05", GlanceStatusFormatter.format(snapshot, nowEpochMs = now))
    }

    @Test
    fun `uses alarm text and falls back to structured weather and note fields`() {
        val snapshot = GlanceStatusSnapshot(
            weather = WeatherStatus(tempLabel = "16°", nextRainLabel = "Rain 17:00"),
            clock = ClockStatus(
                text = "Alarm 07:00",
                kind = FamilyStatusContract.Clock.KIND_ALARM,
                targetEpochMs = 100L,
            ),
            notes = NotesStatus(title = "Dentist"),
        )

        assertEquals(
            "16° · Rain 17:00 · Alarm 07:00 · Dentist",
            GlanceStatusFormatter.format(snapshot, nowEpochMs = 50L),
        )
    }
}
