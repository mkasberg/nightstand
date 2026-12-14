package com.mkasberg.nightstand.alarm

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.WakeMethod
import org.junit.Test
import java.time.DayOfWeek.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class NextAlarmCalculatorTest {
    private val denver = ZoneId.of("America/Denver")
    // 2026-11-24 is a Tuesday.
    private fun at(s: String, zone: ZoneId = denver) = java.time.LocalDateTime.parse(s).atZone(zone)
    private fun rep(h: Int, m: Int, vararg d: java.time.DayOfWeek, id: String = "a", enabled: Boolean = true) =
        Alarm(id = id, hour = h, minute = m, enabled = enabled, schedule = AlarmSchedule.Repeating(d.toSet()))

    @Test fun laterTodayFires() {
        val n = NextAlarmCalculator.nextOccurrence(rep(7, 0, TUESDAY), at("2026-11-24T06:00"))
        assertThat(n).isEqualTo(at("2026-11-24T07:00"))
    }

    @Test fun passedTodayMovesToNextWeekOccurrence() {
        val n = NextAlarmCalculator.nextOccurrence(rep(7, 0, TUESDAY), at("2026-11-24T07:01"))
        assertThat(n).isEqualTo(at("2026-12-01T07:00"))
    }

    @Test fun equalToNowIsNotUpcoming() {
        val n = NextAlarmCalculator.nextOccurrence(rep(7, 0, TUESDAY, WEDNESDAY), at("2026-11-24T07:00"))
        assertThat(n).isEqualTo(at("2026-11-25T07:00"))
    }

    @Test fun weekWraparoundSaturdayToMonday() {
        val n = NextAlarmCalculator.nextOccurrence(rep(6, 30, MONDAY, TUESDAY), at("2026-11-28T10:00"))
        assertThat(n).isEqualTo(at("2026-11-30T06:30"))
    }

    @Test fun picksSoonestChosenDay() {
        val n = NextAlarmCalculator.nextOccurrence(rep(6, 30, FRIDAY, SUNDAY), at("2026-11-24T10:00"))
        assertThat(n).isEqualTo(at("2026-11-27T06:30"))
    }

    @Test fun disabledNeverFires() {
        assertThat(NextAlarmCalculator.nextOccurrence(rep(7, 0, TUESDAY, enabled = false), at("2026-11-24T06:00"))).isNull()
    }

    @Test fun emptyDaysNeverFires() {
        assertThat(NextAlarmCalculator.nextOccurrence(rep(7, 0), at("2026-11-24T06:00"))).isNull()
    }

    @Test fun oneTimeFuturePastAndNow() {
        val a = Alarm(hour = 7, minute = 0, schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 11, 24)))
        assertThat(NextAlarmCalculator.nextOccurrence(a, at("2026-11-24T06:49"))).isEqualTo(at("2026-11-24T07:00"))
        assertThat(NextAlarmCalculator.nextOccurrence(a, at("2026-11-24T06:59"))).isEqualTo(at("2026-11-24T07:00"))
        assertThat(NextAlarmCalculator.nextOccurrence(a, at("2026-11-24T07:00"))).isNull()
        assertThat(NextAlarmCalculator.nextOccurrence(a, at("2026-11-25T00:00"))).isNull()
        assertThat(NextAlarmCalculator.nextOccurrence(a.copy(enabled = false), at("2026-11-23T00:00"))).isNull()
    }

    @Test fun springForwardGapShiftsForward() {
        // 2027-03-14 02:30 does not exist in Denver; it becomes 03:30 MDT.
        val a = rep(2, 30, SUNDAY)
        val n = NextAlarmCalculator.nextOccurrence(a, at("2027-03-13T12:00"))!!
        assertThat(n.toLocalDateTime().toString()).isEqualTo("2027-03-14T03:30")
        assertThat(n.offset.totalSeconds).isEqualTo(-6 * 3600)
    }

    @Test fun fallBackAmbiguousFiresOnceAtEarlierOffset() {
        // 2026-11-01 01:30 occurs twice in Denver; use the first (MDT, -06:00).
        val a = rep(1, 30, SUNDAY)
        val n1 = NextAlarmCalculator.nextOccurrence(a, at("2026-10-31T12:00"))!!
        assertThat(n1.offset.totalSeconds).isEqualTo(-6 * 3600)
        // After the first one, next is a week later, not the repeated 01:30 MST.
        val n2 = NextAlarmCalculator.nextOccurrence(a, n1)!!
        assertThat(n2.toLocalDateTime().toString()).isEqualTo("2026-11-08T01:30")
    }

    @Test fun dstDoesNotShiftWallClockTime() {
        // Day before spring forward at 07:00 -> next day 07:00 local, 23 real hours later.
        val a = rep(7, 0, SATURDAY, SUNDAY)
        val n = NextAlarmCalculator.nextOccurrence(a, at("2027-03-13T07:00"))!!
        assertThat(n.toLocalDateTime().toString()).isEqualTo("2027-03-14T07:00")
    }

    @Test fun skippedOccurrenceIsPassedOver() {
        val a = rep(7, 0, TUESDAY, WEDNESDAY)
        val skip = at("2026-11-24T07:00").toInstant()
        assertThat(NextAlarmCalculator.nextOccurrence(a, at("2026-11-24T06:00"), skip)).isEqualTo(at("2026-11-25T07:00"))
    }

    @Test fun skipOfOneTimeYieldsNull() {
        val a = Alarm(hour = 7, schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 11, 24)))
        assertThat(NextAlarmCalculator.nextOccurrence(a, at("2026-11-24T06:00"), at("2026-11-24T07:00").toInstant())).isNull()
    }

    @Test fun staleSkipDoesNothing() {
        val a = rep(7, 0, TUESDAY, WEDNESDAY)
        val skip = at("2026-11-17T07:00").toInstant()
        assertThat(NextAlarmCalculator.nextOccurrence(a, at("2026-11-24T06:00"), skip)).isEqualTo(at("2026-11-24T07:00"))
    }

    @Test fun snoozeBeatsLaterSchedule() {
        val a = rep(7, 0, WEDNESDAY)
        val now = at("2026-11-24T07:05")
        val sn = at("2026-11-24T07:09").toInstant()
        val up = NextAlarmCalculator.nextForAlarm(a, now, snoozes = mapOf("a" to sn))!!
        assertThat(up.isSnooze).isTrue()
        assertThat(up.triggerAt.toInstant()).isEqualTo(sn)
    }

    @Test fun scheduleBeatsLaterSnooze() {
        val a = rep(7, 0, TUESDAY, WEDNESDAY)
        val now = at("2026-11-24T06:45")
        val sn = at("2026-11-24T07:30").toInstant()
        val up = NextAlarmCalculator.nextForAlarm(a, now, snoozes = mapOf("a" to sn))!!
        assertThat(up.isSnooze).isFalse()
    }

    @Test fun expiredSnoozeIgnored() {
        val a = rep(7, 0, WEDNESDAY)
        val up = NextAlarmCalculator.nextForAlarm(a, at("2026-11-24T08:00"), snoozes = mapOf("a" to at("2026-11-24T07:09").toInstant()))!!
        assertThat(up.isSnooze).isFalse()
    }

    @Test fun snoozeStillFiresForDisabledOneTimeAlarm() {
        val a = Alarm(id = "a", hour = 7, enabled = false, schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 11, 24)))
        val sn = at("2026-11-24T07:09").toInstant()
        val up = NextAlarmCalculator.nextForAlarm(a, at("2026-11-24T07:05"), snoozes = mapOf("a" to sn))
        assertThat(up?.isSnooze).isTrue()
    }

    @Test fun snoozeAndSkipInterplay() {
        // Skipped 07:00 occurrence, but a snooze (from an earlier ring) is still pending: snooze wins, then next week-day.
        val a = rep(7, 0, TUESDAY, WEDNESDAY)
        val now = at("2026-11-24T06:00")
        val skipped = mapOf("a" to at("2026-11-24T07:00").toInstant())
        val snoozes = mapOf("a" to at("2026-11-24T06:30").toInstant())
        assertThat(NextAlarmCalculator.nextForAlarm(a, now, skipped, snoozes)!!.isSnooze).isTrue()
        val after = NextAlarmCalculator.nextForAlarm(a, at("2026-11-24T06:31"), skipped, snoozes)!!
        assertThat(after.triggerAt).isEqualTo(at("2026-11-25T07:00"))
    }

    @Test fun overallNextPicksEarliestAcrossAlarmsAndSortsAll() {
        val a = rep(9, 0, TUESDAY, id = "a")
        val b = rep(6, 0, WEDNESDAY, id = "b")
        val c = rep(7, 0, TUESDAY, id = "c", enabled = false)
        val now = at("2026-11-24T05:00")
        assertThat(NextAlarmCalculator.next(listOf(a, b, c), now)!!.alarm.id).isEqualTo("a")
        assertThat(NextAlarmCalculator.upcomingAll(listOf(a, b, c), now).map { it.alarm.id }).containsExactly("a", "b").inOrder()
        assertThat(NextAlarmCalculator.next(emptyList(), now)).isNull()
    }

    @Test fun usesZoneOfNow() {
        val a = rep(7, 0, TUESDAY, WEDNESDAY)
        val tokyo = ZoneId.of("Asia/Tokyo")
        val n = NextAlarmCalculator.nextOccurrence(a, at("2026-11-24T08:00", tokyo))!!
        assertThat(n.zone).isEqualTo(tokyo)
        assertThat(n.toLocalDateTime().toString()).isEqualTo("2026-11-25T07:00")
    }

    @Test fun sunriseFiresItsRampLengthBeforeTheAlarmTime() {
        val a = rep(7, 0, TUESDAY, WEDNESDAY).copy(wake = WakeMethod.Sunrise(10))
        val up = NextAlarmCalculator.next(listOf(a), at("2026-11-24T06:00"))!!
        assertThat(up.triggerAt).isEqualTo(at("2026-11-24T07:00"))
        assertThat(up.fireAt).isEqualTo(at("2026-11-24T06:50"))
    }

    @Test fun aStartedSunriseIsNoLongerUpcoming() {
        val a = rep(7, 0, TUESDAY, WEDNESDAY).copy(wake = WakeMethod.Sunrise(10))
        // Firing records the occurrence as passed (see AlarmFiring).
        val started = at("2026-11-24T07:00").toInstant()
        assertThat(NextAlarmCalculator.nextOccurrence(a, at("2026-11-24T06:50"), started)).isEqualTo(at("2026-11-25T07:00"))
        assertThat(NextAlarmCalculator.nextOccurrence(a, at("2026-11-24T06:49"))).isEqualTo(at("2026-11-24T07:00"))
    }

    @Test fun anAlarmSavedPartwayIntoItsSunriseWindowFiresAtOnce() {
        // Saved at 1:57 PM for 2:00 PM today, with the default 10-minute sunrise (due to start at 1:50).
        val a = Alarm(id = "a", hour = 14, minute = 0, schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 11, 24)))
        val now = at("2026-11-24T13:57")
        val up = NextAlarmCalculator.next(listOf(a), now)!!
        assertThat(up.triggerAt).isEqualTo(at("2026-11-24T14:00"))
        assertThat(up.fireAt).isEqualTo(at("2026-11-24T13:50")) // already past: the system alarm fires at once
        assertThat(up.isSnooze).isFalse()
    }

    @Test fun aRepeatingAlarmSavedInsideItsSunriseWindowKeepsTodaysOccurrence() {
        val a = rep(7, 0, TUESDAY, WEDNESDAY).copy(wake = WakeMethod.Sunrise(15))
        assertThat(NextAlarmCalculator.nextOccurrence(a, at("2026-11-24T06:55"))).isEqualTo(at("2026-11-24T07:00"))
    }

    @Test fun sunriseRampLengthIsClampedForTheLead() {
        val a = rep(7, 0, TUESDAY).copy(wake = WakeMethod.Sunrise(60))
        assertThat(NextAlarmCalculator.next(listOf(a), at("2026-11-24T06:00"))!!.fireAt).isEqualTo(at("2026-11-24T06:45"))
    }

    @Test fun anEarlierSunriseStartBeatsAnEarlierAlarmTime() {
        val sound = rep(6, 58, TUESDAY, id = "sound") // its sunrise starts at 6:48
        val sunrise = rep(7, 0, TUESDAY, id = "sunrise").copy(wake = WakeMethod.Sunrise(15))
        assertThat(NextAlarmCalculator.next(listOf(sound, sunrise), at("2026-11-24T06:00"))!!.alarm.id).isEqualTo("sunrise")
    }

    @Test fun aSoundAlarmFiresItsSunriseLengthBeforeTheAlarmTime() {
        val a = rep(7, 0, TUESDAY).copy(wake = WakeMethod.Sound(Alarm().let { (it.wake as WakeMethod.Sound).sound }, sunriseMinutes = 15))
        val up = NextAlarmCalculator.next(listOf(a), at("2026-11-24T06:00"))!!
        assertThat(up.triggerAt).isEqualTo(at("2026-11-24T07:00"))
        assertThat(up.fireAt).isEqualTo(at("2026-11-24T06:45"))
        assertThat(NextAlarmCalculator.leadTime(a.copy(wake = WakeMethod.Sound(Alarm().let { (it.wake as WakeMethod.Sound).sound }, 1))))
            .isEqualTo(java.time.Duration.ofMinutes(5))
    }

    @Test fun aSnoozeIsNotShiftedEarly() {
        val a = rep(7, 0, TUESDAY).copy(wake = WakeMethod.Sunrise(10))
        val sn = at("2026-11-24T06:30").toInstant()
        val up = NextAlarmCalculator.nextForAlarm(a, at("2026-11-24T06:00"), snoozes = mapOf("a" to sn))!!
        assertThat(up.fireAt.toInstant()).isEqualTo(sn)
    }
}
