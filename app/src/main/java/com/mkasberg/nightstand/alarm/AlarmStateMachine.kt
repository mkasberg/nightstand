package com.mkasberg.nightstand.alarm

import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.Settings
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Pure transitions of alarm lifecycle events. Each function returns updated data and mutates nothing.
 * Night/day override changes are separate (see `NightModePolicy` and `AlarmFiring`); callers force day
 * mode when a sound alarm fires, is snoozed, dismissed or times out.
 */
object AlarmStateMachine {
    val RING_TIMEOUT: Duration = Duration.ofMinutes(Settings.RING_TIMEOUT_MINUTES.toLong())

    /** Result of an alarm firing: the (possibly disabled) alarm to persist and the new runtime state. */
    data class FireResult(val alarm: Alarm, val state: RuntimeState)

    /** The alarm starts ringing (or its sunrise starts). One-time alarms switch themselves off. */
    fun onFire(alarm: Alarm, state: RuntimeState): FireResult {
        val updated = if (alarm.schedule is AlarmSchedule.OneTime) alarm.copy(enabled = false) else alarm
        return FireResult(updated, state.withoutSnooze(alarm.id))
    }

    /**
     * Snooze: ring again at now + [snoozeMinutes], and mark it as snoozed so the ringing screen stays up.
     * A sunrise before the alarm keeps the screen bright.
     */
    fun snooze(alarmId: String, now: Instant, snoozeMinutes: Int, state: RuntimeState): RuntimeState =
        state.copy(
            snoozedUntil = state.snoozedUntil + (alarmId to now.plus(Duration.ofMinutes(snoozeMinutes.toLong()))),
            snoozedAlarms = state.snoozedAlarms + alarmId,
        )

    /**
     * Dismiss: clears the snooze and ends the sunrise before the alarm, so the screen goes back to normal day
     * brightness. A repeating alarm keeps its schedule.
     */
    fun dismiss(alarmId: String, state: RuntimeState): RuntimeState = endRingSunrise(alarmId, state.withoutSnooze(alarmId))

    /**
     * End the sunrise held for [alarmId]'s ring (on dismiss, timeout, "Dismiss next" or switching it off), so
     * the screen goes back to normal day brightness. A snooze keeps it.
     */
    fun endRingSunrise(alarmId: String, state: RuntimeState): RuntimeState =
        if (state.sunrise?.ringAlarmId == alarmId) state.copy(sunrise = null) else state

    /** True when an alarm that started ringing at [ringStart] has been unanswered for the 5-minute timeout. */
    fun hasTimedOut(ringStart: Instant, now: Instant): Boolean = !now.isBefore(ringStart.plus(RING_TIMEOUT))

    /** Unanswered for 5 minutes counts as dismissed. */
    fun timeout(alarmId: String, state: RuntimeState): RuntimeState = dismiss(alarmId, state)

    /** The user switched the alarm off or deleted it: forget its snooze, skip and the sunrise before its ring. */
    fun onDisabled(alarmId: String, state: RuntimeState): RuntimeState =
        endRingSunrise(alarmId, state.withoutSnooze(alarmId).copy(skippedOccurrences = state.skippedOccurrences - alarmId))

    /**
     * "Dismiss next": cancels the overall next alarm. If that is a scheduled occurrence its instant is
     * recorded as skipped (and its snooze cleared); if it is a snooze wake-up only the snooze is cleared.
     * Skipping the ring of a sound alarm whose sunrise is running also ends that sunrise.
     * Returns the new state and the alarm that was dismissed, or null if there is no next alarm.
     */
    fun dismissNext(
        alarms: List<Alarm>,
        now: ZonedDateTime,
        state: RuntimeState,
    ): Pair<RuntimeState, UpcomingAlarm>? {
        val next = NextAlarmCalculator.next(alarms, now, state.skippedOccurrences, state.snoozedUntil) ?: return null
        val cleared = endRingSunrise(next.alarm.id, state.withoutSnooze(next.alarm.id))
        val updated = if (next.isSnooze) cleared
        else cleared.copy(skippedOccurrences = cleared.skippedOccurrences + (next.alarm.id to next.triggerAt.toInstant()))
        return updated to next
    }

    private fun RuntimeState.withoutSnooze(id: String) = copy(snoozedUntil = snoozedUntil - id, snoozedAlarms = snoozedAlarms - id)
}
