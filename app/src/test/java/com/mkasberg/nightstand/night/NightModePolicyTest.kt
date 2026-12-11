package com.mkasberg.nightstand.night

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.alarm.NextAlarmCalculator
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.NightOverrideMode
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class NightModePolicyTest {
    private val zone = ZoneId.of("America/Denver")
    private val policy = NightModePolicy()
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone)
    private val none: (ZonedDateTime) -> ZonedDateTime? = { null }
    private fun alarmAfter(vararg alarms: Alarm): (ZonedDateTime) -> ZonedDateTime? =
        { from -> NextAlarmCalculator.next(alarms.toList(), from)?.fireAt }
    private val daily630 = Alarm(id = "a", hour = 6, minute = 30)

    private fun decide(now: String, light: NightMode?, o: NightOverride? = null) =
        policy.decide(at(now).toInstant(), o, light)

    // --- light ---
    @Test fun followsTheLight() {
        assertThat(decide("2026-11-24T14:00", NightMode.NIGHT).mode).isEqualTo(NightMode.NIGHT)
        assertThat(decide("2026-11-24T22:00", NightMode.DAY).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun dayWithoutAnyLightReading() {
        assertThat(decide("2026-11-24T23:00", null).mode).isEqualTo(NightMode.DAY)
    }

    // --- overrides ---
    @Test fun forceNightHoldsUntilTheNextAlarmWhateverTheLight() {
        val now = at("2026-11-24T20:00")
        val o = policy.forceNight(now, alarmAfter(daily630), "Night mode now")
        // Until the alarm fires: the start of the 6:30 sound alarm's 10-minute sunrise.
        assertThat(o.until).isEqualTo(at("2026-11-25T06:20").toInstant())
        assertThat(decide("2026-11-25T06:19", NightMode.DAY, o).mode).isEqualTo(NightMode.NIGHT)
        val after = decide("2026-11-25T06:20", NightMode.DAY, o)
        assertThat(after.mode).isEqualTo(NightMode.DAY)
        assertThat(after.overrideExpired).isTrue()
        assertThat(decide("2026-11-25T06:20", NightMode.NIGHT, o).mode).isEqualTo(NightMode.NIGHT)
    }

    @Test fun forceNightWithoutAlarmHasNoEnd() {
        val o = policy.forceNight(at("2026-11-24T15:00"), none, "Night mode now")
        assertThat(o.until).isNull()
        assertThat(decide("2026-12-24T15:00", NightMode.DAY, o).mode).isEqualTo(NightMode.NIGHT)
    }

    @Test fun forceDayHoldsInTheDarkUntilTheLightSaysDay() {
        val o = policy.forceDay(at("2026-11-25T05:00").toInstant(), "Day mode now")
        val dark = decide("2026-11-25T09:00", NightMode.NIGHT, o)
        assertThat(dark.mode).isEqualTo(NightMode.DAY)
        assertThat(dark.override).isEqualTo(o)
        assertThat(dark.overrideExpired).isFalse()
        // Lights on: the override is done, so the next lights-off switches to night.
        val lit = decide("2026-11-25T09:05", NightMode.DAY, o)
        assertThat(lit.mode).isEqualTo(NightMode.DAY)
        assertThat(lit.overrideExpired).isTrue()
    }

    @Test fun forceDayWithoutAnyLightReadingHoldsDay() {
        val o = NightOverride.forceDay(at("2026-11-24T21:30").toInstant(), "Day mode now")
        assertThat(o.mode).isEqualTo(NightOverrideMode.FORCED_DAY)
        assertThat(decide("2026-11-26T21:30", null, o).mode).isEqualTo(NightMode.DAY)
    }
}
