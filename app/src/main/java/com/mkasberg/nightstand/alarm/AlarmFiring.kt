package com.mkasberg.nightstand.alarm

import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.SunriseRampState
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.night.NightMode
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Pure decision of what happens when the system alarm for an alarm goes off. */
object AlarmFiring {
    sealed interface Plan {
        /** Nothing to do: the alarm no longer exists or was switched off. */
        data object Ignore : Plan

        /** Ring [alarm] with its sound. */
        data class Ring(val alarm: Alarm, val sound: WakeMethod.Sound) : Plan

        /** Start a sunrise: a silent alarm's, or the one before a sound alarm rings. */
        data class Sunrise(val alarm: Alarm, val ramp: SunriseRampState) : Plan

        /** A sunrise during a forced night ("Night mode now"): stay dark, start no ramp (a sound still rings). */
        data class SunriseSuppressed(val alarm: Alarm) : Plan
    }

    /**
     * @property alarm the alarm to store (a one-time alarm is switched off)
     * @property runtime the runtime state to store (snooze consumed, day mode forced, sunrise recorded,
     *   overrides cleared)
     */
    data class Result(val plan: Plan, val alarm: Alarm?, val runtime: RuntimeState)

    /**
     * [alarm] goes off at [now]. A scheduled fire of a disabled alarm is ignored; a snooze wake-up still
     * rings (a one-time alarm disables itself when it first fires). Ringing forces day mode. A sunrise clears
     * any override instead, so that once it ends the room's light decides; it does nothing visible while a
     * forced night still holds (only a sound ends that).
     *
     * A sound alarm's scheduled fire is the start of its sunrise, [NextAlarmCalculator.leadTime] before the
     * alarm time. The ring at the alarm time is stored as a pending wake-up in `snoozedUntil`, so it is
     * scheduled, rings and can be skipped like a snooze (and rings even though a one-time alarm has switched
     * itself off). Its sunrise holds full brightness, whatever the room's light, until the ringing ends.
     */
    fun fire(alarm: Alarm?, isSnooze: Boolean, runtime: RuntimeState, now: Instant): Result {
        if (alarm == null || (!alarm.enabled && !isSnooze)) return Result(Plan.Ignore, alarm, runtime)
        val fired = AlarmStateMachine.onFire(alarm, runtime)
        return when (val wake = alarm.wake) {
            is WakeMethod.Sound -> if (isSnooze) {
                val day = fired.state.copy(nightOverride = NightOverride.forceDay(now, "alarm ${alarm.describe()} went off"))
                Result(Plan.Ring(fired.alarm, wake), fired.alarm, day)
            } else {
                val lead = NextAlarmCalculator.leadTime(alarm)
                val ringAt = roundToMinute(now.plus(lead))
                val pending = fired.state.copy(snoozedUntil = fired.state.snoozedUntil + (alarm.id to ringAt))
                if (runtime.nightOverride?.holdsNightAt(now) == true) {
                    return Result(Plan.SunriseSuppressed(fired.alarm), fired.alarm, pending)
                }
                val ramp = SunriseRampState(now, wake.clampedSunriseMinutes, ringAlarmId = alarm.id)
                Result(Plan.Sunrise(fired.alarm, ramp), fired.alarm, pending.copy(nightOverride = null, sunrise = ramp))
            }
            is WakeMethod.Sunrise -> {
                if (runtime.nightOverride?.holdsNightAt(now) == true) {
                    return Result(Plan.SunriseSuppressed(fired.alarm), fired.alarm, fired.state)
                }
                // Already bright (lights on before the alarm): the ramp still runs, but there is no hold.
                val bright = now.takeIf { runtime.lightMode == NightMode.DAY }
                val ramp = SunriseRampState(now, wake.clampedRampMinutes, bright)
                Result(Plan.Sunrise(fired.alarm, ramp), fired.alarm, fired.state.copy(nightOverride = null, sunrise = ramp))
            }
        }
    }

    /** Alarm times are on whole minutes: a system alarm that went off a few seconds late still rings on time. */
    private fun roundToMinute(t: Instant): Instant = t.plusSeconds(30).truncatedTo(ChronoUnit.MINUTES)
}

/** "07:30 'Work'" style label for the event log. */
fun Alarm.describe(): String =
    String.format(Locale.ROOT, "%02d:%02d", hour, minute) + label.takeIf { it.isNotBlank() }?.let { " '$it'" }.orEmpty()
