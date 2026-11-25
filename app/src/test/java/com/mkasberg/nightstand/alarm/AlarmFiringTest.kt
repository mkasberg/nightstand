package com.mkasberg.nightstand.alarm

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.NightOverrideMode
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.WakeMethod
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class AlarmFiringTest {
    private val now = Instant.parse("2026-11-25T14:00:00Z")

    @Test fun soundAlarmRingsAndForcesDay() {
        val a = Alarm(id = "a")
        val r = AlarmFiring.fire(a, false, RuntimeState(nightOverride = NightOverride.forceNight(now, null)), now)
        assertThat(r.plan).isInstanceOf(AlarmFiring.Plan.Ring::class.java)
        assertThat(r.runtime.nightOverride!!.mode).isEqualTo(NightOverrideMode.FORCED_DAY)
        assertThat(r.alarm!!.enabled).isTrue()
    }

    @Test fun oneTimeAlarmSwitchesItselfOff() {
        val a = Alarm(id = "o", schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 11, 25)))
        val r = AlarmFiring.fire(a, false, RuntimeState(), now)
        assertThat(r.alarm!!.enabled).isFalse()
        assertThat(r.plan).isInstanceOf(AlarmFiring.Plan.Ring::class.java)
    }

    @Test fun firingConsumesTheSnooze() {
        val r = AlarmFiring.fire(Alarm(id = "a"), true, RuntimeState(snoozedUntil = mapOf("a" to now)), now)
        assertThat(r.runtime.snoozedUntil).isEmpty()
    }

    @Test fun snoozeOfADisabledOneTimeAlarmStillRings() {
        val a = Alarm(id = "o", enabled = false, schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 11, 25)))
        assertThat(AlarmFiring.fire(a, true, RuntimeState(), now).plan).isInstanceOf(AlarmFiring.Plan.Ring::class.java)
    }

    @Test fun scheduledFireOfADisabledOrMissingAlarmIsIgnored() {
        assertThat(AlarmFiring.fire(Alarm(id = "a", enabled = false), false, RuntimeState(), now).plan).isEqualTo(AlarmFiring.Plan.Ignore)
        assertThat(AlarmFiring.fire(null, false, RuntimeState(), now).plan).isEqualTo(AlarmFiring.Plan.Ignore)
    }

    @Test fun sunriseRecordsTheRampAndClampsItsLength() {
        val a = Alarm(id = "s", wake = WakeMethod.Sunrise(rampMinutes = 40))
        val r = AlarmFiring.fire(a, false, RuntimeState(), now)
        val plan = r.plan as AlarmFiring.Plan.Sunrise
        assertThat(plan.ramp.startAt).isEqualTo(now)
        assertThat(plan.ramp.rampMinutes).isEqualTo(15)
        assertThat(r.runtime.sunrise).isEqualTo(plan.ramp)
        assertThat(r.runtime.nightOverride!!.mode).isEqualTo(NightOverrideMode.FORCED_DAY)
    }
}
