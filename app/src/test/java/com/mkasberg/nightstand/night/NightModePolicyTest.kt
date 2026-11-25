package com.mkasberg.nightstand.night

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.alarm.NextAlarmCalculator
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.Settings
import com.mkasberg.nightstand.model.WeatherLocation
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class NightModePolicyTest {
    private val zone = ZoneId.of("America/Denver")
    private val policy = NightModePolicy()
    private val base = Settings() // fixed 21:00 -> 07:00
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone)
    private val none: (ZonedDateTime) -> ZonedDateTime? = { null }
    private fun alarmAfter(vararg alarms: Alarm): (ZonedDateTime) -> ZonedDateTime? =
        { from -> NextAlarmCalculator.next(alarms.toList(), from)?.triggerAt }
    private val daily630 = Alarm(id = "a", hour = 6, minute = 30)
    private fun snap(state: NightMode, night: ZonedDateTime? = null, day: ZonedDateTime? = null) =
        DetectorSnapshot(state, night?.toInstant(), day?.toInstant())

    private fun mode(now: String, s: Settings = base, o: NightOverride? = null, sensor: DetectorSnapshot? = null,
                     after: (ZonedDateTime) -> ZonedDateTime? = none) =
        policy.decide(at(now), s, o, sensor, after)

    // --- schedule mode ---
    @Test fun fixedScheduleDayBeforeStart() { assertThat(mode("2026-11-24T20:59").mode).isEqualTo(NightMode.DAY) }
    @Test fun fixedScheduleNightAtStart() { assertThat(mode("2026-11-24T21:00").mode).isEqualTo(NightMode.NIGHT) }
    @Test fun fixedScheduleNightAfterMidnight() { assertThat(mode("2026-11-25T03:00").mode).isEqualTo(NightMode.NIGHT) }
    @Test fun fixedScheduleDayAtFixedEnd() {
        assertThat(mode("2026-11-25T06:59").mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-25T07:00").mode).isEqualTo(NightMode.DAY)
    }
    @Test fun alarmEndsNightEarly() {
        val after = alarmAfter(daily630)
        assertThat(mode("2026-11-25T06:29", after = after).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-25T06:30", after = after).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun alarmLaterThanFixedEndKeepsNightUntilAlarm() {
        val after = alarmAfter(Alarm(id = "l", hour = 9))
        assertThat(mode("2026-11-25T08:00", after = after).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-25T09:00", after = after).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun alarmBeyond24hFallsBackToFixedEnd() {
        val monOnly = Alarm(id = "m", hour = 6, schedule = AlarmSchedule.Repeating(setOf(DayOfWeek.MONDAY)))
        // 2026-11-24 is Tuesday: next Monday alarm is days away.
        assertThat(mode("2026-11-25T06:59", after = alarmAfter(monOnly)).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-25T07:00", after = alarmAfter(monOnly)).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun daytimeAfterAlarmIsNotNightBecauseTomorrowsAlarmIsNear() {
        // 07:30, alarm tomorrow 06:30 is 23h away: night must be keyed off the start S, not now.
        assertThat(mode("2026-11-25T07:30", after = alarmAfter(daily630)).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun fixedStartAfterMidnightConfig() {
        val s = base.copy(fixedNightStartMinute = 30, fixedNightEndMinute = 6 * 60)
        assertThat(mode("2026-11-25T00:29", s).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-25T00:30", s).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-25T06:00", s).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun sunsetBasedScheduleWithOffset() {
        val denver = WeatherLocation("Denver", "Colorado", 39.74, -104.99)
        val s = base.copy(weatherLocation = denver, sunsetOffsetMinutes = 30)
        val sunset = SunCalculator.sunset(denver.lat, denver.lon, java.time.LocalDate.of(2026, 11, 24), zone)!!
        val start = sunset.plusMinutes(30)
        assertThat(sunset.hour).isEqualTo(16)
        assertThat(policy.decide(start.minusMinutes(1), s, null, null, none).mode).isEqualTo(NightMode.DAY)
        assertThat(policy.decide(start, s, null, null, none).mode).isEqualTo(NightMode.NIGHT)
        assertThat(at("2026-11-24T20:00").let { policy.decide(it, s, null, null, none).mode }).isEqualTo(NightMode.NIGHT)
    }
    @Test fun negativeSunsetOffset() {
        val denver = WeatherLocation("Denver", null, 39.74, -104.99)
        val s = base.copy(weatherLocation = denver, sunsetOffsetMinutes = -60)
        val sunset = SunCalculator.sunset(denver.lat, denver.lon, java.time.LocalDate.of(2026, 11, 24), zone)!!
        assertThat(policy.decide(sunset.minusMinutes(59), s, null, null, none).mode).isEqualTo(NightMode.NIGHT)
    }
    @Test fun polarLocationFallsBackToFixedStart() {
        val s = base.copy(weatherLocation = WeatherLocation("Longyearbyen", null, 78.22, 15.65))
        val z = ZoneId.of("Arctic/Longyearbyen")
        assertThat(policy.nightStartOn(java.time.LocalDate.of(2026, 12, 21), z, s).toLocalTime().toString()).isEqualTo("21:00")
    }

    // --- sensor mode ---
    @Test fun sensorStateWinsOverSchedule() {
        assertThat(mode("2026-11-24T12:00", sensor = snap(NightMode.NIGHT)).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-24T23:00", sensor = snap(NightMode.DAY)).mode).isEqualTo(NightMode.DAY)
    }

    // --- overrides ---
    @Test fun forceNightHoldsUntilScheduledEnd() {
        val now = at("2026-11-24T15:00")
        val o = policy.forceNight(now, base, alarmAfter(daily630))
        assertThat(o.until).isEqualTo(at("2026-11-25T06:30").toInstant())
        assertThat(mode("2026-11-24T15:00", o = o).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-25T06:29", o = o).mode).isEqualTo(NightMode.NIGHT)
        val after = mode("2026-11-25T06:30", o = o, after = alarmAfter(daily630))
        assertThat(after.mode).isEqualTo(NightMode.DAY)
        assertThat(after.overrideExpired).isTrue()
    }
    @Test fun forceNightWithoutAlarmUsesFixedEnd() {
        val o = policy.forceNight(at("2026-11-24T15:00"), base, none)
        assertThat(o.until).isEqualTo(at("2026-11-25T07:00").toInstant())
    }
    @Test fun forceNightInSensorModeEndsWhenDetectorGoesDay() {
        val set = at("2026-11-24T22:00")
        val o = NightOverride.forceNight(set.toInstant(), at("2026-11-25T07:00").toInstant())
        // Room dark: detector NIGHT, no new day transition: stays night.
        assertThat(mode("2026-11-25T01:00", o = o, sensor = snap(NightMode.NIGHT, at("2026-11-24T21:00"))).overrideExpired).isFalse()
        // Lights on later: detector transitions to DAY after the override was set.
        val d = mode("2026-11-25T01:00", o = o, sensor = snap(NightMode.DAY, at("2026-11-24T21:00"), at("2026-11-25T00:55")))
        assertThat(d.mode).isEqualTo(NightMode.DAY)
        assertThat(d.overrideExpired).isTrue()
    }
    @Test fun forceNightInLitRoomWithSensorHoldsNight() {
        val o = NightOverride.forceNight(at("2026-11-24T15:00").toInstant(), at("2026-11-25T07:00").toInstant())
        assertThat(mode("2026-11-24T16:00", o = o, sensor = snap(NightMode.DAY)).mode).isEqualTo(NightMode.NIGHT)
    }

    @Test fun forceDayHoldsThroughScheduledNightStartUntilNextOne() {
        // 21:30 during scheduled night: user taps Day mode now.
        val o = policy.forceDay(at("2026-11-24T21:30").toInstant())
        assertThat(mode("2026-11-24T21:31", o = o).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-25T08:00", o = o).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-25T20:59", o = o).mode).isEqualTo(NightMode.DAY)
        val d = mode("2026-11-25T21:00", o = o)
        assertThat(d.mode).isEqualTo(NightMode.NIGHT)
        assertThat(d.overrideExpired).isTrue()
    }
    @Test fun forceDayBeforeNightStartExpiresAtThatStart() {
        val o = policy.forceDay(at("2026-11-24T20:00").toInstant())
        assertThat(mode("2026-11-24T20:59", o = o).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-24T21:00", o = o).mode).isEqualTo(NightMode.NIGHT)
    }
    @Test fun alarmDismissedAtMorningKeepsDayUntilEvening() {
        val o = policy.forceDay(at("2026-11-25T06:31").toInstant())
        assertThat(mode("2026-11-25T12:00", o = o, after = alarmAfter(daily630)).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun dismissNextAtMidnightDuringNightForcesDayUntilNextNight() {
        val o = policy.forceDay(at("2026-11-25T00:10").toInstant())
        assertThat(mode("2026-11-25T03:00", o = o).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-25T21:00", o = o).mode).isEqualTo(NightMode.NIGHT)
    }
    @Test fun forceDaySensorHoldsUntilDetectorEntersNightAgain() {
        val set = at("2026-11-25T06:31")
        val o = NightOverride.forceDay(set.toInstant())
        // Detector had gone NIGHT earlier (before override): not a new transition.
        assertThat(mode("2026-11-25T06:32", o = o, sensor = snap(NightMode.NIGHT, at("2026-11-25T01:00"))).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-25T06:40", o = o, sensor = snap(NightMode.DAY, at("2026-11-25T01:00"), at("2026-11-25T06:35"))).mode).isEqualTo(NightMode.DAY)
        val d = mode("2026-11-25T21:05", o = o, sensor = snap(NightMode.NIGHT, at("2026-11-25T21:04"), at("2026-11-25T06:35")))
        assertThat(d.mode).isEqualTo(NightMode.NIGHT)
        assertThat(d.overrideExpired).isTrue()
    }
    @Test fun forceDayInDarkRoomSensorStillNightHoldsDay() {
        // Day mode now while detector is NIGHT (dark room): stays DAY until a fresh NIGHT transition.
        val o = NightOverride.forceDay(at("2026-11-25T02:00").toInstant())
        assertThat(mode("2026-11-25T02:05", o = o, sensor = snap(NightMode.NIGHT, at("2026-11-25T00:00"))).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun noOverrideNoExpiryFlag() {
        assertThat(mode("2026-11-24T12:00").overrideExpired).isFalse()
    }
    @Test fun nextNightStartAfterIsStrictlyAfter() {
        assertThat(policy.nextNightStart(at("2026-11-24T21:00"), base)).isEqualTo(at("2026-11-25T21:00"))
        assertThat(policy.nextNightStart(at("2026-11-24T10:00"), base)).isEqualTo(at("2026-11-24T21:00"))
    }
    @Test fun overrideSurvivesRestartBecauseItIsPureData() {
        val o = NightOverride.forceDay(at("2026-11-24T21:30").toInstant())
        val json = com.mkasberg.nightstand.data.NightstandJson
        val restored = json.decodeFromString(NightOverride.serializer(), json.encodeToString(NightOverride.serializer(), o))
        assertThat(mode("2026-11-24T22:00", o = restored).mode).isEqualTo(NightMode.DAY)
    }
}
