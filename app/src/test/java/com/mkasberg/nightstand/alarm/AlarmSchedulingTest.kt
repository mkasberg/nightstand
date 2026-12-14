package com.mkasberg.nightstand.alarm

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.WakeMethod
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmSchedulingTest {
    private val zone = ZoneId.of("America/Denver")
    private val now = ZonedDateTime.of(2026, 11, 24, 22, 0, 0, 0, zone) // Tuesday evening

    private fun daily(id: String, h: Int, m: Int = 0) = Alarm(id = id, hour = h, minute = m)

    @Test fun noAlarmsMeansNothingToSchedule() {
        assertThat(AlarmScheduling.target(emptyList(), RuntimeState(), now)).isNull()
    }

    @Test fun picksTheEarliestOfSeveralAlarms() {
        val t = AlarmScheduling.target(listOf(daily("late", 9), daily("early", 6, 30)), RuntimeState(), now)!!
        assertThat(t.alarmId).isEqualTo("early")
        // A sound alarm's sunrise starts 10 minutes (the default) before it rings.
        assertThat(t.triggerAt).isEqualTo(ZonedDateTime.of(2026, 11, 25, 6, 20, 0, 0, zone).toInstant())
        assertThat(t.isSnooze).isFalse()
    }

    @Test fun aSunriseIsScheduledToEndAtTheAlarmTime() {
        val t = AlarmScheduling.target(listOf(daily("s", 7).copy(wake = WakeMethod.Sunrise(12))), RuntimeState(), now)!!
        assertThat(t.triggerAt).isEqualTo(ZonedDateTime.of(2026, 11, 25, 6, 48, 0, 0, zone).toInstant())
    }

    @Test fun aSoundAlarmIsScheduledForTheStartOfItsSunrise() {
        val a = daily("a", 7).copy(wake = WakeMethod.Sound(Alarm().let { (it.wake as WakeMethod.Sound).sound }, sunriseMinutes = 5))
        val t = AlarmScheduling.target(listOf(a), RuntimeState(), now)!!
        assertThat(t.triggerAt).isEqualTo(ZonedDateTime.of(2026, 11, 25, 6, 55, 0, 0, zone).toInstant())
        assertThat(t.isSnooze).isFalse()
    }

    @Test fun disabledAlarmsAreNotScheduled() {
        assertThat(AlarmScheduling.target(listOf(daily("a", 7).copy(enabled = false)), RuntimeState(), now)).isNull()
    }

    @Test fun aSnoozeBeforeTheNextAlarmWins() {
        val until = now.plusMinutes(9).toInstant()
        val t = AlarmScheduling.target(listOf(daily("a", 7)), RuntimeState(snoozedUntil = mapOf("a" to until)), now)!!
        assertThat(t.isSnooze).isTrue()
        assertThat(t.triggerAt).isEqualTo(until)
    }

    @Test fun aSkippedOccurrenceMovesToTheFollowingOne() {
        val skipped = ZonedDateTime.of(2026, 11, 25, 7, 0, 0, 0, zone).toInstant()
        val t = AlarmScheduling.target(listOf(daily("a", 7)), RuntimeState(skippedOccurrences = mapOf("a" to skipped)), now)!!
        assertThat(t.triggerAt).isEqualTo(ZonedDateTime.of(2026, 11, 26, 6, 50, 0, 0, zone).toInstant())
    }

    @Test fun oneTimeAlarmInThePastIsDropped() {
        val a = Alarm(id = "o", schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 11, 20)))
        assertThat(AlarmScheduling.target(listOf(a), RuntimeState(), now)).isNull()
    }

    @Test fun weekdayAlarmSkipsTheWeekend() {
        val a = Alarm(id = "w", schedule = AlarmSchedule.Repeating(setOf(DayOfWeek.MONDAY)))
        val t = AlarmScheduling.target(listOf(a), RuntimeState(), now)!!
        assertThat(t.triggerAt).isEqualTo(ZonedDateTime.of(2026, 11, 30, 6, 50, 0, 0, zone).toInstant())
    }

    @Test fun staleSnoozeInThePastIsIgnored() {
        val t = AlarmScheduling.target(listOf(daily("a", 7)), RuntimeState(snoozedUntil = mapOf("a" to Instant.EPOCH)), now)!!
        assertThat(t.isSnooze).isFalse()
    }

    @Test fun anAlarmSavedPartwayIntoItsSunriseFiresAtOnceAndOnlyOnce() {
        // Saved at 1:57 PM for a one-time 2:00 PM sound alarm with the default 10-minute sunrise.
        val saved = ZonedDateTime.of(2026, 12, 14, 13, 57, 0, 0, zone)
        val alarmAt = ZonedDateTime.of(2026, 12, 14, 14, 0, 0, 0, zone).toInstant()
        val a = Alarm(id = "a", hour = 14, minute = 0, schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 12, 14)))
        val t = AlarmScheduling.target(listOf(a), RuntimeState(), saved)!!
        assertThat(t.triggerAt).isEqualTo(ZonedDateTime.of(2026, 12, 14, 13, 50, 0, 0, zone).toInstant())
        assertThat(t.occurrence).isEqualTo(alarmAt)

        // It fires at once; the sunrise is already 70% through and the ring is pending at 2:00 PM.
        val fired = AlarmFiring.fire(a, false, RuntimeState(), saved.toInstant(), t.occurrence)
        val again = AlarmScheduling.target(listOfNotNull(fired.alarm), fired.runtime, saved.plusSeconds(1))!!
        assertThat(again.isSnooze).isTrue()
        assertThat(again.triggerAt).isEqualTo(alarmAt)
    }

    @Test fun aRepeatingAlarmIsNotScheduledAgainOnceItsSunriseStarted() {
        val start = ZonedDateTime.of(2026, 11, 25, 6, 50, 0, 0, zone)
        val a = daily("a", 7).copy(wake = WakeMethod.Sunrise(10))
        val t = AlarmScheduling.target(listOf(a), RuntimeState(), start.minusMinutes(1))!!
        val fired = AlarmFiring.fire(a, false, RuntimeState(), start.toInstant(), t.occurrence)
        val next = AlarmScheduling.target(listOf(a), fired.runtime, start.plusSeconds(1))!!
        assertThat(next.triggerAt).isEqualTo(ZonedDateTime.of(2026, 11, 26, 6, 50, 0, 0, zone).toInstant())
    }
}
