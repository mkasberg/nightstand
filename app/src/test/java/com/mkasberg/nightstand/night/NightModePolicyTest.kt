package com.mkasberg.nightstand.night

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.alarm.NextAlarmCalculator
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.Settings
import com.mkasberg.nightstand.model.WakeMethod
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class NightModePolicyTest {
    private val zone = ZoneId.of("America/Denver")
    private val policy = NightModePolicy()
    private val base = Settings() // night starts 21:00
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone)
    private val none: (ZonedDateTime) -> ZonedDateTime? = { null }
    private fun alarmAfter(vararg alarms: Alarm): (ZonedDateTime) -> ZonedDateTime? =
        { from -> NextAlarmCalculator.next(alarms.toList(), from)?.fireAt }
    private val daily630 = Alarm(id = "a", hour = 6, minute = 30)

    private fun mode(now: String, s: Settings = base, o: NightOverride? = null, after: (ZonedDateTime) -> ZonedDateTime? = none) =
        policy.decide(at(now), s, o, after)

    // --- schedule ---
    @Test fun dayBeforeStart() { assertThat(mode("2026-11-24T20:59", after = alarmAfter(daily630)).mode).isEqualTo(NightMode.DAY) }
    @Test fun nightAtStart() { assertThat(mode("2026-11-24T21:00").mode).isEqualTo(NightMode.NIGHT) }
    @Test fun nightAfterMidnight() { assertThat(mode("2026-11-25T03:00").mode).isEqualTo(NightMode.NIGHT) }
    @Test fun alarmEndsNight() {
        val after = alarmAfter(daily630)
        assertThat(mode("2026-11-25T06:29", after = after).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-25T06:30", after = after).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-25T12:00", after = after).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun sunriseAlarmEndsNightWhenItsRampStarts() {
        val after = alarmAfter(Alarm(id = "s", hour = 7, wake = WakeMethod.Sunrise(10)))
        assertThat(mode("2026-11-25T06:49", after = after).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-25T06:50", after = after).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun withoutAnAlarmNightDoesNotEndByItself() {
        assertThat(mode("2026-11-25T07:00").mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-25T15:00").mode).isEqualTo(NightMode.NIGHT)
    }
    @Test fun alarmDaysAwayKeepsNightUntilIt() {
        val monOnly = Alarm(id = "m", hour = 6, schedule = AlarmSchedule.Repeating(setOf(DayOfWeek.MONDAY)))
        // 2026-11-24 is a Tuesday: with only a Monday alarm, night lasts through the days until it.
        assertThat(mode("2026-11-25T12:00", after = alarmAfter(monOnly)).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-30T05:59", after = alarmAfter(monOnly)).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-30T06:00", after = alarmAfter(monOnly)).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun daytimeAfterAlarmIsNotNightBecauseTomorrowsAlarmIsNear() {
        // Night is keyed off the start S, not now.
        assertThat(mode("2026-11-25T07:30", after = alarmAfter(daily630)).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun startAfterMidnight() {
        val s = base.copy(nightStartMinute = 30)
        val after = alarmAfter(daily630)
        assertThat(mode("2026-11-25T00:29", s, after = after).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-25T00:30", s, after = after).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-25T06:30", s, after = after).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun scheduleDecisionHasNoOverride() {
        assertThat(mode("2026-11-24T22:00").override).isNull()
    }

    // --- overrides ---
    @Test fun forceNightHoldsUntilTheNextAlarm() {
        val now = at("2026-11-24T15:00")
        val o = policy.forceNight(now, alarmAfter(daily630), "Night mode now")
        assertThat(o.until).isEqualTo(at("2026-11-25T06:30").toInstant())
        assertThat(o.reason).isEqualTo("Night mode now")
        assertThat(mode("2026-11-24T15:00", o = o).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-24T15:00", o = o).override).isEqualTo(o)
        assertThat(mode("2026-11-25T06:29", o = o).mode).isEqualTo(NightMode.NIGHT)
        val after = mode("2026-11-25T06:30", o = o, after = alarmAfter(daily630))
        assertThat(after.mode).isEqualTo(NightMode.DAY)
        assertThat(after.overrideExpired).isTrue()
    }
    @Test fun forceNightWithoutAlarmHasNoEnd() {
        val o = policy.forceNight(at("2026-11-24T15:00"), none, "Night mode now")
        assertThat(o.until).isNull()
        assertThat(mode("2026-11-26T15:00", o = o).mode).isEqualTo(NightMode.NIGHT)
        assertThat(mode("2026-11-26T15:00", o = o).overrideExpired).isFalse()
    }

    @Test fun forceDayHoldsThroughScheduledNightStartUntilNextOne() {
        // 21:30 during scheduled night: user taps Day mode now.
        val o = policy.forceDay(at("2026-11-24T21:30").toInstant(), "Day mode now")
        assertThat(mode("2026-11-24T21:31", o = o).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-25T08:00", o = o).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-25T20:59", o = o).mode).isEqualTo(NightMode.DAY)
        val d = mode("2026-11-25T21:00", o = o)
        assertThat(d.mode).isEqualTo(NightMode.NIGHT)
        assertThat(d.overrideExpired).isTrue()
        assertThat(d.override).isNull()
    }
    @Test fun forceDayBeforeNightStartExpiresAtThatStart() {
        val o = policy.forceDay(at("2026-11-24T20:00").toInstant(), "Day mode now")
        assertThat(mode("2026-11-24T20:59", o = o).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-24T21:00", o = o).mode).isEqualTo(NightMode.NIGHT)
    }
    @Test fun alarmDismissedAtMorningKeepsDayUntilEvening() {
        val o = policy.forceDay(at("2026-11-25T06:31").toInstant(), "alarm dismissed")
        assertThat(mode("2026-11-25T12:00", o = o, after = alarmAfter(daily630)).mode).isEqualTo(NightMode.DAY)
    }
    @Test fun dismissNextAtMidnightDuringNightForcesDayUntilNextNight() {
        val o = policy.forceDay(at("2026-11-25T00:10").toInstant(), "Dismiss next")
        assertThat(mode("2026-11-25T03:00", o = o).mode).isEqualTo(NightMode.DAY)
        assertThat(mode("2026-11-25T21:00", o = o).mode).isEqualTo(NightMode.NIGHT)
    }
    @Test fun noOverrideNoExpiryFlag() {
        assertThat(mode("2026-11-24T12:00").overrideExpired).isFalse()
    }
    @Test fun nextNightStartAfterIsStrictlyAfter() {
        assertThat(policy.nextNightStart(at("2026-11-24T21:00"), base)).isEqualTo(at("2026-11-25T21:00"))
        assertThat(policy.nextNightStart(at("2026-11-24T10:00"), base)).isEqualTo(at("2026-11-24T21:00"))
    }
    @Test fun overrideSurvivesRestartBecauseItIsPureData() {
        val o = NightOverride.forceDay(at("2026-11-24T21:30").toInstant(), "Day mode now")
        val json = com.mkasberg.nightstand.data.NightstandJson
        val restored = json.decodeFromString(NightOverride.serializer(), json.encodeToString(NightOverride.serializer(), o))
        assertThat(restored).isEqualTo(o)
        assertThat(mode("2026-11-24T22:00", o = restored).mode).isEqualTo(NightMode.DAY)
    }
}
