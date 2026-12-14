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
     *
     * [occurrence] is a scheduled fire's alarm time. It is usually [now] plus the lead, but an alarm saved or
     * switched on partway into its sunrise window fires at once: its ramp then starts partway through, so it
     * still ends (and a sound still rings) at the alarm time. Without it (or if it has already passed) the
     * alarm time is taken to be [now] plus the lead. A scheduled fire records its occurrence in
     * `skippedOccurrences`, so it is not scheduled again while its alarm time is still ahead.
     */
    fun fire(alarm: Alarm?, isSnooze: Boolean, runtime: RuntimeState, now: Instant, occurrence: Instant? = null): Result {
        if (alarm == null || (!alarm.enabled && !isSnooze)) return Result(Plan.Ignore, alarm, runtime)
        val fired = AlarmStateMachine.onFire(alarm, runtime)
        val lead = NextAlarmCalculator.leadTime(alarm)
        val alarmAt = occurrence?.takeIf { it.isAfter(now) } ?: roundToMinute(now.plus(lead))
        val startAt = if (isSnooze) now else alarmAt.minus(lead)
        val passed = if (isSnooze) fired.state
        else fired.state.copy(skippedOccurrences = fired.state.skippedOccurrences + (alarm.id to alarmAt))
        return when (val wake = alarm.wake) {
            is WakeMethod.Sound -> if (isSnooze) {
                val day = fired.state.copy(nightOverride = NightOverride.forceDay(now, "alarm ${alarm.describe()} went off"))
                Result(Plan.Ring(fired.alarm, wake), fired.alarm, day)
            } else {
                val pending = passed.copy(snoozedUntil = passed.snoozedUntil + (alarm.id to alarmAt))
                if (runtime.nightOverride?.holdsNightAt(now) == true) {
                    return Result(Plan.SunriseSuppressed(fired.alarm), fired.alarm, pending)
                }
                val ramp = SunriseRampState(startAt, wake.clampedSunriseMinutes, ringAlarmId = alarm.id)
                Result(Plan.Sunrise(fired.alarm, ramp), fired.alarm, pending.copy(nightOverride = null, sunrise = ramp))
            }
            is WakeMethod.Sunrise -> {
                if (runtime.nightOverride?.holdsNightAt(now) == true) {
                    return Result(Plan.SunriseSuppressed(fired.alarm), fired.alarm, passed)
                }
                // Already bright (lights on before the alarm): the ramp still runs, but there is no hold.
                val bright = now.takeIf { runtime.lightMode == NightMode.DAY }
                val ramp = SunriseRampState(startAt, wake.clampedRampMinutes, bright)
                Result(Plan.Sunrise(fired.alarm, ramp), fired.alarm, passed.copy(nightOverride = null, sunrise = ramp))
            }
        }
    }

    /** Alarm times are on whole minutes: a system alarm that went off a few seconds late still rings on time. */
    private fun roundToMinute(t: Instant): Instant = t.plusSeconds(30).truncatedTo(ChronoUnit.MINUTES)
}

/** "07:30 'Work'" style label for the event log. */
fun Alarm.describe(): String =
    String.format(Locale.ROOT, "%02d:%02d", hour, minute) + label.takeIf { it.isNotBlank() }?.let { " '$it'" }.orEmpty()
