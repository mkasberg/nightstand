package com.mkasberg.nightstand.night

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class SunCalculatorTest {
    private fun minutesBetween(a: ZonedDateTime, b: ZonedDateTime) = Math.abs(Duration.between(a, b).toSeconds()) / 60.0

    @Test fun denverSummerSolstice() {
        val z = ZoneId.of("America/Denver")
        val t = SunCalculator.sunTimes(39.74, -104.99, LocalDate.of(2026, 6, 21), z)!!
        assertThat(minutesBetween(t.sunset, ZonedDateTime.of(2026, 6, 21, 20, 31, 0, 0, z))).isAtMost(2.0)
        assertThat(minutesBetween(t.sunrise, ZonedDateTime.of(2026, 6, 21, 5, 32, 0, 0, z))).isAtMost(2.0)
    }

    @Test fun newYorkWinterSolstice() {
        val z = ZoneId.of("America/New_York")
        val t = SunCalculator.sunTimes(40.71, -74.01, LocalDate.of(2026, 12, 21), z)!!
        assertThat(minutesBetween(t.sunset, ZonedDateTime.of(2026, 12, 21, 16, 32, 0, 0, z))).isAtMost(2.0)
        assertThat(minutesBetween(t.sunrise, ZonedDateTime.of(2026, 12, 21, 7, 17, 0, 0, z))).isAtMost(2.0)
    }

    @Test fun equatorEquinox() {
        // At lon 0, lat 0 around the March equinox: ~12h07m of daylight, centered a few minutes before 12:00 UTC.
        val t = SunCalculator.sunTimes(0.0, 0.0, LocalDate.of(2026, 3, 20), ZoneOffset.UTC)!!
        assertThat(minutesBetween(t.sunrise, ZonedDateTime.of(2026, 3, 20, 6, 3, 0, 0, ZoneOffset.UTC))).isAtMost(3.0)
        assertThat(minutesBetween(t.sunset, ZonedDateTime.of(2026, 3, 20, 18, 10, 0, 0, ZoneOffset.UTC))).isAtMost(3.0)
        val len = Duration.between(t.sunrise, t.sunset).toMinutes()
        assertThat(len).isIn(com.google.common.collect.Range.closed(12L * 60 + 4, 12L * 60 + 10))
    }

    @Test fun southernHemisphereSydneySolstice() {
        val z = ZoneId.of("Australia/Sydney")
        val t = SunCalculator.sunTimes(-33.87, 151.21, LocalDate.of(2026, 12, 21), z)!!
        assertThat(minutesBetween(t.sunrise, ZonedDateTime.of(2026, 12, 21, 5, 41, 0, 0, z))).isAtMost(3.0)
        assertThat(minutesBetween(t.sunset, ZonedDateTime.of(2026, 12, 21, 20, 5, 0, 0, z))).isAtMost(3.0)
    }

    @Test fun resultIsOnRequestedLocalDateAndZone() {
        val z = ZoneId.of("America/Denver")
        val t = SunCalculator.sunTimes(39.74, -104.99, LocalDate.of(2026, 6, 21), z)!!
        assertThat(t.sunset.toLocalDate()).isEqualTo(LocalDate.of(2026, 6, 21))
        assertThat(t.sunset.zone).isEqualTo(z)
        assertThat(t.sunrise.isBefore(t.sunset)).isTrue()
    }

    @Test fun sunsetGetsEarlierInAutumn() {
        val z = ZoneId.of("America/Denver")
        val oct = SunCalculator.sunset(39.74, -104.99, LocalDate.of(2026, 10, 1), z)!!
        val nov = SunCalculator.sunset(39.74, -104.99, LocalDate.of(2026, 11, 24), z)!!
        assertThat(nov.toLocalTime().isBefore(oct.toLocalTime())).isTrue()
    }

    @Test fun polarNightAndMidnightSunAreNull() {
        assertThat(SunCalculator.sunTimes(78.22, 15.65, LocalDate.of(2026, 12, 21), ZoneId.of("Arctic/Longyearbyen"))).isNull()
        assertThat(SunCalculator.sunTimes(78.22, 15.65, LocalDate.of(2026, 6, 21), ZoneId.of("Arctic/Longyearbyen"))).isNull()
    }

    @Test fun datelineEastLongitudeStillLandsOnDate() {
        val z = ZoneId.of("Pacific/Auckland")
        val t = SunCalculator.sunTimes(-36.85, 174.76, LocalDate.of(2026, 6, 21), z)!!
        assertThat(t.sunset.toLocalDate()).isEqualTo(LocalDate.of(2026, 6, 21))
        assertThat(t.sunset.hour).isEqualTo(17)
    }
}
