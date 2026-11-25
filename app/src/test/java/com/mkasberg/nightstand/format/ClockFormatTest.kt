package com.mkasberg.nightstand.format

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class ClockFormatTest {
    private fun t(h: Int, m: Int) = LocalTime.of(h, m)

    @Test fun twelveHour() {
        assertThat(ClockFormat.time(t(7, 5), false)).isEqualTo(TimeText("7:05", "AM"))
        assertThat(ClockFormat.time(t(0, 0), false)).isEqualTo(TimeText("12:00", "AM"))
        assertThat(ClockFormat.time(t(12, 0), false)).isEqualTo(TimeText("12:00", "PM"))
        assertThat(ClockFormat.time(t(12, 59), false)).isEqualTo(TimeText("12:59", "PM"))
        assertThat(ClockFormat.time(t(13, 30), false)).isEqualTo(TimeText("1:30", "PM"))
        assertThat(ClockFormat.time(t(23, 59), false)).isEqualTo(TimeText("11:59", "PM"))
    }

    @Test fun twentyFourHourUsesHmm() {
        assertThat(ClockFormat.time(t(7, 5), true)).isEqualTo(TimeText("7:05", null))
        assertThat(ClockFormat.time(t(19, 30), true)).isEqualTo(TimeText("19:30", null))
        assertThat(ClockFormat.time(t(0, 9), true)).isEqualTo(TimeText("0:09", null))
    }

    @Test fun timeString() {
        assertThat(ClockFormat.timeString(t(7, 5), false)).isEqualTo("7:05 AM")
        assertThat(ClockFormat.timeString(t(19, 30), true)).isEqualTo("19:30")
    }

    @Test fun date() {
        assertThat(ClockFormat.date(LocalDate.of(2026, 11, 24), Locale.US)).isEqualTo("Tuesday, November 24")
        assertThat(ClockFormat.date(LocalDate.of(2027, 1, 5), Locale.US)).isEqualTo("Tuesday, January 5")
    }

    @Test fun nextAlarm() {
        val z = ZoneId.of("America/Denver")
        val wed630 = ZonedDateTime.of(2026, 11, 25, 6, 30, 0, 0, z)
        assertThat(ClockFormat.nextAlarm(wed630, false, Locale.US)).isEqualTo("Wed 6:30 AM")
        assertThat(ClockFormat.nextAlarm(wed630, true, Locale.US)).isEqualTo("Wed 06:30")
        assertThat(ClockFormat.nextAlarm(wed630.withHour(18), true, Locale.US)).isEqualTo("Wed 18:30")
        assertThat(ClockFormat.nextAlarm(wed630.withHour(0).withMinute(5), false, Locale.US)).isEqualTo("Wed 12:05 AM")
    }
}
