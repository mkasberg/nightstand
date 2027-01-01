package com.mkasberg.nightstand.ui.ringing

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.alarm.AlarmStateMachine
import com.mkasberg.nightstand.format.TimeText
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSound
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.Settings
import com.mkasberg.nightstand.model.WakeMethod
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class RingingViewModelTest {
    private val clock = Clock.fixed(Instant.EPOCH, ZoneId.of("America/Denver"))
    private val alarm = Alarm(id = "a", hour = 6, minute = 30, label = "Work days", wake = WakeMethod.Sound(AlarmSound.Bundled("bit-quest")))
    private val ringAt = Instant.parse("2026-11-25T13:30:00Z") // 6:30 AM in Denver

    @Test fun ringingShowsTheTitleAndCurrentTime() {
        val ui = RingingViewModel.toUi(alarm, Settings(), RuntimeState(), ringAt.plusSeconds(60), clock)
        assertThat(ui.title).isEqualTo("Work days")
        assertThat(ui.time).isEqualTo(TimeText("6:31", "AM"))
        assertThat(ui.snoozedUntil).isNull()
    }

    @Test fun anAlarmWithoutALabelIsTitledAlarm() {
        val ui = RingingViewModel.toUi(alarm.copy(label = ""), Settings(), RuntimeState(), ringAt, clock)
        assertThat(ui.title).isEqualTo("Alarm")
    }

    @Test fun snoozedShowsWhenItRingsAgainAndTheClockMovesOn() {
        val st = AlarmStateMachine.snooze("a", ringAt, 9, RuntimeState())
        val ui = RingingViewModel.toUi(alarm, Settings(), st, ringAt.plusSeconds(4 * 60), clock)
        assertThat(ui.time).isEqualTo(TimeText("6:34", "AM"))
        assertThat(ui.snoozedUntil).isEqualTo("6:39 AM")
    }

    @Test fun theRingPendingAfterASunriseIsNotShownAsSnoozed() {
        val st = RuntimeState(snoozedUntil = mapOf("a" to ringAt))
        assertThat(RingingViewModel.toUi(alarm, Settings(), st, ringAt.minusSeconds(60), clock).snoozedUntil).isNull()
    }
}
