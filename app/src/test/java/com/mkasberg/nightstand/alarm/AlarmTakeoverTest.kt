package com.mkasberg.nightstand.alarm

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSound
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.WakeMethod
import org.junit.Test
import java.time.Instant

class AlarmTakeoverTest {
    private val now = Instant.parse("2026-11-25T13:30:00Z")
    private val ids = setOf("a", "b")

    private fun current(ringing: String? = null, state: RuntimeState, at: Instant = now) =
        AlarmTakeovers.current(ringing, state, ids, at)

    @Test fun nothingRingingOrSnoozedLeavesTheClock() {
        assertThat(current(state = RuntimeState())).isNull()
    }

    @Test fun aRingingAlarmTakesTheScreen() {
        assertThat(current("a", RuntimeState())).isEqualTo(AlarmTakeover("a"))
    }

    @Test fun aSnoozedAlarmKeepsTheScreenUntilItRingsAgain() {
        val st = AlarmStateMachine.snooze("a", now, 9, RuntimeState())
        assertThat(current(state = st)).isEqualTo(AlarmTakeover("a", now.plusSeconds(540)))
        assertThat(current(state = st, at = now.plusSeconds(539))).isEqualTo(AlarmTakeover("a", now.plusSeconds(540)))
    }

    @Test fun dismissingASnoozedAlarmGivesBackTheClock() {
        val st = AlarmStateMachine.snooze("a", now, 9, RuntimeState())
        assertThat(current(state = AlarmStateMachine.dismiss("a", st))).isNull()
    }

    @Test fun ringingAgainAfterTheSnoozeShowsItRinging() {
        val snoozed = AlarmStateMachine.snooze("a", now, 9, RuntimeState())
        val fired = AlarmFiring.fire(Alarm(id = "a"), true, snoozed, now.plusSeconds(540)).runtime
        assertThat(fired.snoozedAlarms).isEmpty()
        assertThat(current("a", fired, now.plusSeconds(540))).isEqualTo(AlarmTakeover("a"))
    }

    @Test fun theRingPendingAfterASunriseIsNotASnooze() {
        val a = Alarm(id = "a", wake = WakeMethod.Sound(AlarmSound.Bundled("default"), sunriseMinutes = 10))
        val st = AlarmFiring.fire(a, false, RuntimeState(), now).runtime
        assertThat(st.snoozedUntil).containsKey("a")
        assertThat(current(state = st)).isNull()
    }

    @Test fun aSnoozeWhoseRingNeverCameLetsTheClockBackAfterTheGrace() {
        val st = AlarmStateMachine.snooze("a", now, 9, RuntimeState())
        val end = now.plusSeconds(540)
        assertThat(current(state = st, at = end.plusSeconds(59))).isNotNull()
        assertThat(current(state = st, at = end.plus(AlarmTakeovers.SNOOZE_GRACE))).isNull()
    }

    @Test fun aSnoozeOfAnAlarmThatNoLongerExistsIsIgnored() {
        val st = AlarmStateMachine.snooze("gone", now, 9, RuntimeState())
        assertThat(current(state = st)).isNull()
    }

    @Test fun theSnoozeThatRingsFirstWins() {
        val st = AlarmStateMachine.snooze("b", now, 5, AlarmStateMachine.snooze("a", now, 9, RuntimeState()))
        assertThat(current(state = st)!!.alarmId).isEqualTo("b")
        // Another alarm ringing meanwhile takes the screen.
        assertThat(current("a", st)).isEqualTo(AlarmTakeover("a"))
    }
}
