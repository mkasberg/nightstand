package com.mkasberg.nightstand.format

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Time text split so the UI can draw AM/PM smaller; [amPm] is null in 24-hour mode. */
data class TimeText(val time: String, val amPm: String?)

/** Pure display formatting. */
object ClockFormat {
    /** 12-hour: "7:05" + "AM" ("12:30" + "AM" at midnight). 24-hour: "H:mm" ("7:05", "19:30"). */
    fun time(time: LocalTime, use24Hour: Boolean): TimeText {
        val minute = "%02d".format(time.minute)
        return if (use24Hour) {
            TimeText("${time.hour}:$minute", null)
        } else {
            val h = time.hour % 12
            TimeText("${if (h == 0) 12 else h}:$minute", if (time.hour < 12) "AM" else "PM")
        }
    }

    /** Joined single string, e.g. "7:05 AM" or "19:30". */
    fun timeString(time: LocalTime, use24Hour: Boolean): String =
        time(time, use24Hour).let { if (it.amPm == null) it.time else "${it.time} ${it.amPm}" }

    /** "Tuesday, November 24". */
    fun date(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern("EEEE, MMMM d", locale).format(date)

    /** "Wed 6:30 AM" in 12-hour mode, "Wed 06:30" in 24-hour mode (zero-padded, as the spec example). */
    fun nextAlarm(at: ZonedDateTime, use24Hour: Boolean, locale: Locale = Locale.getDefault()): String {
        val day = at.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        val time = if (use24Hour) "%02d:%02d".format(at.hour, at.minute) else timeString(at.toLocalTime(), false)
        return "$day $time"
    }

    /** Short weekday name, e.g. "Wed". */
    fun shortDay(day: DayOfWeek, locale: Locale = Locale.getDefault()): String = day.getDisplayName(TextStyle.SHORT, locale)
}
