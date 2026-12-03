package com.crowleysimon.launcher.ui.screens.log

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Compact timestamps for a 480×640 screen. */
object NotificationLogFormat {
    fun timestamp(postedAt: Long, clock: Clock, locale: Locale): String {
        val moment = Instant.ofEpochMilli(postedAt).atZone(clock.zone)
        val pattern = if (moment.toLocalDate() == LocalDate.now(clock)) "HH:mm" else "d MMM"
        return DateTimeFormatter.ofPattern(pattern, locale).format(moment)
    }
}
