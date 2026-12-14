package com.mkasberg.nightstand.alarm

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.AlarmSound
import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.NightOverrideMode
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.SunriseRampState
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.night.NightMode
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class AlarmFiringTest {
    private val now = Instant.parse("2026-11-25T14:00:00Z")
    private val sound = AlarmSound.Bundled("default")

    @Test fun soundAlarmRingsAndForcesDay() {
        val a = Alarm(id = "a")
        val r = AlarmFiring.fire(a, true, RuntimeState(nightOverride = NightOverride.forceNight(now, null)), now)
        assertThat(r.plan).isInstanceOf(AlarmFiring.Plan.Ring::class.java)
        assertThat(r.runtime.nightOverride!!.mode).isEqualTo(NightOverrideMode.FORCED_DAY)
        assertThat(r.alarm!!.enabled).isTrue()
    }

    @Test fun soundAlarmStartsItsSunriseAndRingsAtTheAlarmTime() {
        val a = Alarm(id = "a", wake = WakeMethod.Sound(sound, sunriseMinutes = 12))
        val r = AlarmFiring.fire(a, false, RuntimeState(nightOverride = NightOverride.forceDay(now.minusSeconds(3600)), lightMode = NightMode.DAY), now)
        val plan = r.plan as AlarmFiring.Plan.Sunrise
        assertThat(plan.ramp).isEqualTo(SunriseRampState(now, 12, brightAt = null, ringAlarmId = "a"))
        assertThat(r.runtime.sunrise).isEqualTo(plan.ramp)
        assertThat(r.runtime.snoozedUntil).containsExactly("a", now.plusSeconds(12 * 60))
        assertThat(r.runtime.nightOverride).isNull()
    }

    @Test fun soundAlarmRingsOnTheMinuteWhenItsSunriseStartsLate() {
        val a = Alarm(id = "a", wake = WakeMethod.Sound(sound, sunriseMinutes = 10))
        val r = AlarmFiring.fire(a, false, RuntimeState(), now.plusSeconds(7))
        assertThat(r.runtime.snoozedUntil).containsExactly("a", now.plusSeconds(600))
    }

    @Test fun soundAlarmDuringAForcedNightSkipsTheSunriseButStillRings() {
        val night = NightOverride.forceNight(now.minusSeconds(60), now.plusSeconds(3600))
        val r = AlarmFiring.fire(Alarm(id = "a"), false, RuntimeState(nightOverride = night), now)
        assertThat(r.plan).isInstanceOf(AlarmFiring.Plan.SunriseSuppressed::class.java)
        assertThat(r.runtime.sunrise).isNull()
        assertThat(r.runtime.nightOverride).isEqualTo(night)
        assertThat(r.runtime.snoozedUntil).containsExactly("a", now.plusSeconds(600))
    }

    @Test fun oneTimeAlarmSwitchesItselfOffAndStillRingsAfterItsSunrise() {
        val a = Alarm(id = "o", schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 11, 25)))
        val r = AlarmFiring.fire(a, false, RuntimeState(), now)
        assertThat(r.alarm!!.enabled).isFalse()
        assertThat(r.plan).isInstanceOf(AlarmFiring.Plan.Sunrise::class.java)
        val ring = AlarmFiring.fire(r.alarm, true, r.runtime, now.plusSeconds(600))
        assertThat(ring.plan).isInstanceOf(AlarmFiring.Plan.Ring::class.java)
        assertThat(ring.runtime.snoozedUntil).isEmpty()
        assertThat(ring.runtime.sunrise).isEqualTo(r.runtime.sunrise) // full brightness while it rings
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
    }

    @Test fun sunriseClearsAForcedDaySoTheLightDecidesAfterIt() {
        val a = Alarm(id = "s", wake = WakeMethod.Sunrise(10))
        val r = AlarmFiring.fire(a, false, RuntimeState(nightOverride = NightOverride.forceDay(now.minusSeconds(3600))), now)
        assertThat(r.plan).isInstanceOf(AlarmFiring.Plan.Sunrise::class.java)
        assertThat(r.runtime.nightOverride).isNull()
    }

    @Test fun sunriseRecordsWhetherTheRoomIsAlreadyBright() {
        val a = Alarm(id = "s", wake = WakeMethod.Sunrise(10))
        val dark = AlarmFiring.fire(a, false, RuntimeState(lightMode = NightMode.NIGHT), now).runtime.sunrise!!
        assertThat(dark.brightAt).isNull()
        val bright = AlarmFiring.fire(a, false, RuntimeState(lightMode = NightMode.DAY), now).runtime.sunrise!!
        assertThat(bright.brightAt).isEqualTo(now)
    }

    @Test fun sunriseDuringAForcedNightStaysDark() {
        val a = Alarm(id = "s", wake = WakeMethod.Sunrise(10))
        val night = NightOverride.forceNight(now.minusSeconds(60), now.plusSeconds(3600))
        val r = AlarmFiring.fire(a, false, RuntimeState(nightOverride = night), now)
        assertThat(r.plan).isInstanceOf(AlarmFiring.Plan.SunriseSuppressed::class.java)
        assertThat(r.runtime.nightOverride).isEqualTo(night)
        assertThat(r.runtime.sunrise).isNull()
    }

    @Test fun sunriseAfterAForcedNightEndsStartsTheRamp() {
        val a = Alarm(id = "s", wake = WakeMethod.Sunrise(10))
        val night = NightOverride.forceNight(now.minusSeconds(3600), now)
        val r = AlarmFiring.fire(a, false, RuntimeState(nightOverride = night), now)
        assertThat(r.plan).isInstanceOf(AlarmFiring.Plan.Sunrise::class.java)
        assertThat(r.runtime.nightOverride).isNull()
    }

    @Test fun anAlarmFiredPartwayIntoItsSunriseStillEndsAndRingsAtTheAlarmTime() {
        // Saved 3 minutes before the alarm time, with a 10-minute sunrise: it fires at once.
        val alarmAt = now.plusSeconds(180)
        val a = Alarm(id = "a", schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 11, 25)))
        val r = AlarmFiring.fire(a, false, RuntimeState(), now, occurrence = alarmAt)
        val plan = r.plan as AlarmFiring.Plan.Sunrise
        assertThat(plan.ramp.startAt).isEqualTo(alarmAt.minusSeconds(600))
        assertThat(r.runtime.snoozedUntil).containsExactly("a", alarmAt)
        assertThat(r.runtime.skippedOccurrences).containsExactly("a", alarmAt)
        assertThat(r.alarm!!.enabled).isFalse()
    }

    @Test fun aSilentSunriseFiredLateStillEndsAtTheAlarmTime() {
        val alarmAt = now.plusSeconds(120)
        val a = Alarm(id = "s", wake = WakeMethod.Sunrise(10))
        val r = AlarmFiring.fire(a, false, RuntimeState(), now, occurrence = alarmAt)
        assertThat(r.runtime.sunrise!!.startAt).isEqualTo(alarmAt.minusSeconds(600))
        assertThat(r.runtime.skippedOccurrences).containsExactly("s", alarmAt)
    }

    @Test fun anOccurrenceAlreadyPastFallsBackToTheLeadFromNow() {
        val a = Alarm(id = "a", wake = WakeMethod.Sound(sound, sunriseMinutes = 10))
        val r = AlarmFiring.fire(a, false, RuntimeState(), now, occurrence = now.minusSeconds(60))
        assertThat(r.runtime.snoozedUntil).containsExactly("a", now.plusSeconds(600))
    }

    @Test fun aSnoozeRecordsNoPassedOccurrence() {
        val r = AlarmFiring.fire(Alarm(id = "a"), true, RuntimeState(snoozedUntil = mapOf("a" to now)), now)
        assertThat(r.runtime.skippedOccurrences).isEmpty()
    }
}
