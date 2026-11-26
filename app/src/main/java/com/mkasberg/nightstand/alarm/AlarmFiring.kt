package com.mkasberg.nightstand.alarm

import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.SunriseRampState
import com.mkasberg.nightstand.model.WakeMethod
import java.time.Instant
import java.util.Locale

/** Pure decision of what happens when the system alarm for an alarm goes off. */
object AlarmFiring {
    sealed interface Plan {
        /** Nothing to do: the alarm no longer exists or was switched off. */
        data object Ignore : Plan

        /** Ring [alarm] with its sound. */
        data class Ring(val alarm: Alarm, val sound: WakeMethod.Sound) : Plan

        /** Start the silent sunrise. */
        data class Sunrise(val alarm: Alarm, val ramp: SunriseRampState) : Plan

        /** A sunrise during a forced night ("Night mode now"): stay dark, start no ramp. */
        data class SunriseSuppressed(val alarm: Alarm) : Plan
    }

    /**
     * @property alarm the alarm to store (a one-time alarm is switched off)
     * @property runtime the runtime state to store (snooze consumed, day mode forced, sunrise recorded)
     */
    data class Result(val plan: Plan, val alarm: Alarm?, val runtime: RuntimeState)

    /**
     * [alarm] goes off at [now]. A scheduled fire of a disabled alarm is ignored; a snooze wake-up still
     * rings (a one-time alarm disables itself when it first fires). Ringing and sunrise both force day mode,
     * except that a sunrise does nothing visible while a forced night still holds; only a sound ends it.
     */
    fun fire(alarm: Alarm?, isSnooze: Boolean, runtime: RuntimeState, now: Instant): Result {
        if (alarm == null || (!alarm.enabled && !isSnooze)) return Result(Plan.Ignore, alarm, runtime)
        val fired = AlarmStateMachine.onFire(alarm, runtime)
        val kind = if (alarm.wake is WakeMethod.Sunrise) "sunrise alarm" else "alarm"
        val day = fired.state.copy(nightOverride = NightOverride.forceDay(now, "$kind ${alarm.describe()} went off"))
        return when (val wake = alarm.wake) {
            is WakeMethod.Sound -> Result(Plan.Ring(fired.alarm, wake), fired.alarm, day)
            is WakeMethod.Sunrise -> {
                if (runtime.nightOverride?.holdsNightAt(now) == true) {
                    return Result(Plan.SunriseSuppressed(fired.alarm), fired.alarm, fired.state)
                }
                val ramp = SunriseRampState(now, wake.clampedRampMinutes)
                Result(Plan.Sunrise(fired.alarm, ramp), fired.alarm, day.copy(sunrise = ramp))
            }
        }
    }
}

/** "07:30 'Work'" style label for the event log. */
fun Alarm.describe(): String =
    String.format(Locale.ROOT, "%02d:%02d", hour, minute) + label.takeIf { it.isNotBlank() }?.let { " '$it'" }.orEmpty()
