package com.mkasberg.nightstand.alarm

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.SunriseRampState
import org.junit.Test
import java.time.DayOfWeek.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class AlarmStateMachineTest {
    private val zone = ZoneId.of("America/Denver")
    private fun at(s: String) = java.time.LocalDateTime.parse(s).atZone(zone)
    private val rep = Alarm(id = "r", hour = 7, schedule = AlarmSchedule.Repeating(setOf(TUESDAY, WEDNESDAY)))
    private val once = Alarm(id = "o", hour = 8, schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 11, 24)))

    @Test fun fireDisablesOneTimeOnly() {
        assertThat(AlarmStateMachine.onFire(once, RuntimeState()).alarm.enabled).isFalse()
        assertThat(AlarmStateMachine.onFire(rep, RuntimeState()).alarm.enabled).isTrue()
    }

    @Test fun fireClearsPendingSnooze() {
        val st = RuntimeState(snoozedUntil = mapOf("r" to Instant.EPOCH, "x" to Instant.EPOCH))
        assertThat(AlarmStateMachine.onFire(rep, st).state.snoozedUntil.keys).containsExactly("x")
    }

    @Test fun snoozeSetsNowPlusMinutes() {
        val now = Instant.parse("2026-11-24T14:00:00Z")
        val st = AlarmStateMachine.snooze("r", now, 9, RuntimeState())
        assertThat(st.snoozedUntil["r"]).isEqualTo(Instant.parse("2026-11-24T14:09:00Z"))
    }

    @Test fun snoozeIsMarkedAsASnoozeUntilDismissedFiredOrSwitchedOff() {
        val now = Instant.parse("2026-11-24T14:00:00Z")
        val st = AlarmStateMachine.snooze("r", now, 9, RuntimeState())
        assertThat(st.snoozedAlarms).containsExactly("r")
        assertThat(AlarmStateMachine.dismiss("r", st).snoozedAlarms).isEmpty()
        assertThat(AlarmStateMachine.onFire(rep, st).state.snoozedAlarms).isEmpty()
        assertThat(AlarmStateMachine.onDisabled("r", st).snoozedAlarms).isEmpty()
        assertThat(AlarmStateMachine.dismissNext(listOf(rep), at("2026-11-24T07:00"), st)!!.first.snoozedAlarms).isEmpty()
    }

    @Test fun snoozeAgainReplaces() {
        val st1 = AlarmStateMachine.snooze("r", Instant.parse("2026-11-24T14:00:00Z"), 9, RuntimeState())
        val st2 = AlarmStateMachine.snooze("r", Instant.parse("2026-11-24T14:09:00Z"), 9, st1)
        assertThat(st2.snoozedUntil["r"]).isEqualTo(Instant.parse("2026-11-24T14:18:00Z"))
    }

    @Test fun dismissAndTimeoutClearSnoozeButKeepOthers() {
        val st = RuntimeState(snoozedUntil = mapOf("r" to Instant.EPOCH, "x" to Instant.EPOCH))
        assertThat(AlarmStateMachine.dismiss("r", st).snoozedUntil.keys).containsExactly("x")
        assertThat(AlarmStateMachine.timeout("r", st)).isEqualTo(AlarmStateMachine.dismiss("r", st))
    }

    @Test fun timeoutAfterFiveMinutes() {
        val start = Instant.parse("2026-11-24T14:00:00Z")
        assertThat(AlarmStateMachine.hasTimedOut(start, start.plusSeconds(299))).isFalse()
        assertThat(AlarmStateMachine.hasTimedOut(start, start.plusSeconds(300))).isTrue()
    }

    @Test fun dismissNextSkipsOverallNextOccurrence() {
        val now = at("2026-11-24T05:00")
        val (st, up) = AlarmStateMachine.dismissNext(listOf(rep), now, RuntimeState())!!
        assertThat(up.triggerAt).isEqualTo(at("2026-11-24T07:00"))
        assertThat(st.skippedOccurrences["r"]).isEqualTo(at("2026-11-24T07:00").toInstant())
        // The next alarm is now Wednesday.
        assertThat(NextAlarmCalculator.next(listOf(rep), now, st.skippedOccurrences, st.snoozedUntil)!!.triggerAt)
            .isEqualTo(at("2026-11-25T07:00"))
    }

    @Test fun dismissNextTwiceSkipsTheFollowingOne() {
        val now = at("2026-11-24T05:00")
        val (st1, _) = AlarmStateMachine.dismissNext(listOf(rep), now, RuntimeState())!!
        val (st2, up2) = AlarmStateMachine.dismissNext(listOf(rep), now, st1)!!
        assertThat(up2.triggerAt).isEqualTo(at("2026-11-25T07:00"))
        assertThat(st2.skippedOccurrences["r"]).isEqualTo(at("2026-11-25T07:00").toInstant())
    }

    @Test fun dismissNextPicksEarliestAlarmOnly() {
        val other = rep.copy(id = "z", hour = 9)
        val (st, up) = AlarmStateMachine.dismissNext(listOf(other, rep), at("2026-11-24T05:00"), RuntimeState())!!
        assertThat(up.alarm.id).isEqualTo("r")
        assertThat(st.skippedOccurrences.keys).containsExactly("r")
    }

    @Test fun dismissNextOfSnoozeClearsSnoozeOnly() {
        val now = at("2026-11-24T07:05")
        val st0 = RuntimeState(snoozedUntil = mapOf("r" to at("2026-11-24T07:09").toInstant()))
        val (st, up) = AlarmStateMachine.dismissNext(listOf(rep), now, st0)!!
        assertThat(up.isSnooze).isTrue()
        assertThat(st.snoozedUntil).isEmpty()
        assertThat(st.skippedOccurrences).isEmpty()
    }

    @Test fun dismissNextWithNoAlarmIsNull() {
        assertThat(AlarmStateMachine.dismissNext(listOf(rep.copy(enabled = false)), at("2026-11-24T05:00"), RuntimeState())).isNull()
    }

    @Test fun dismissNextDoesNotMutateInput() {
        val st = RuntimeState()
        AlarmStateMachine.dismissNext(listOf(rep), at("2026-11-24T05:00"), st)
        assertThat(st).isEqualTo(RuntimeState())
    }

    @Test fun endRingSunriseEndsOnlyTheSunriseBeforeThatAlarm() {
        val forR = RuntimeState(sunrise = SunriseRampState(Instant.EPOCH, 10, ringAlarmId = "r"))
        assertThat(AlarmStateMachine.endRingSunrise("r", forR).sunrise).isNull()
        assertThat(AlarmStateMachine.endRingSunrise("x", forR)).isEqualTo(forR)
        val silent = RuntimeState(sunrise = SunriseRampState(Instant.EPOCH, 10))
        assertThat(AlarmStateMachine.endRingSunrise("r", silent)).isEqualTo(silent)
    }

    @Test fun snoozeKeepsTheSunriseButDismissAndTimeoutEndIt() {
        val st = RuntimeState(sunrise = SunriseRampState(Instant.EPOCH, 10, ringAlarmId = "r"))
        val now = Instant.parse("2026-11-24T14:00:00Z")
        assertThat(AlarmStateMachine.snooze("r", now, 9, st).sunrise).isEqualTo(st.sunrise)
        assertThat(AlarmStateMachine.dismiss("r", st).sunrise).isNull()
        assertThat(AlarmStateMachine.timeout("r", st).sunrise).isNull()
    }

    @Test fun dismissNextDuringASoundAlarmsSunriseEndsIt() {
        val now = at("2026-11-24T06:55")
        val st = RuntimeState(
            snoozedUntil = mapOf("r" to at("2026-11-24T07:00").toInstant()),
            skippedOccurrences = mapOf("r" to at("2026-11-24T07:00").toInstant()), // recorded when its sunrise started
            sunrise = SunriseRampState(at("2026-11-24T06:50").toInstant(), 10, ringAlarmId = "r"),
        )
        val (updated, next) = AlarmStateMachine.dismissNext(listOf(rep), now, st)!!
        assertThat(next.isSnooze).isTrue()
        assertThat(updated.snoozedUntil).isEmpty()
        assertThat(updated.sunrise).isNull()
    }

    @Test fun onDisabledEndsTheSunriseBeforeItsRing() {
        val st = RuntimeState(sunrise = SunriseRampState(Instant.EPOCH, 10, ringAlarmId = "r"))
        assertThat(AlarmStateMachine.onDisabled("r", st).sunrise).isNull()
    }

    @Test fun onDisabledForgetsSnoozeAndSkip() {
        val st = RuntimeState(snoozedUntil = mapOf("r" to Instant.EPOCH), skippedOccurrences = mapOf("r" to Instant.EPOCH))
        val out = AlarmStateMachine.onDisabled("r", st)
        assertThat(out.snoozedUntil).isEmpty()
        assertThat(out.skippedOccurrences).isEmpty()
    }

    @Test fun fullCycleRingSnoozeRingDismiss() {
        var st = RuntimeState()
        val fired = AlarmStateMachine.onFire(once, st); st = fired.state
        st = AlarmStateMachine.snooze("o", at("2026-11-24T08:00").toInstant(), 9, st)
        // Snooze is next even though the one-time alarm disabled itself.
        assertThat(NextAlarmCalculator.next(listOf(fired.alarm), at("2026-11-24T08:01"), st.skippedOccurrences, st.snoozedUntil)!!.isSnooze).isTrue()
        st = AlarmStateMachine.dismiss("o", st)
        assertThat(NextAlarmCalculator.next(listOf(fired.alarm), at("2026-11-24T08:10"), st.skippedOccurrences, st.snoozedUntil)).isNull()
    }
}
