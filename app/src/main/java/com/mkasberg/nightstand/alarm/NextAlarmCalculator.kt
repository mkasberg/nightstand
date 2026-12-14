package com.mkasberg.nightstand.alarm

import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.WakeMethod
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

/**
 * The next occurrence of an [alarm]: [triggerAt] is the alarm time the user set (or the snooze end);
 * [isSnooze] when that is a snooze wake-up rather than its schedule.
 */
data class UpcomingAlarm(val alarm: Alarm, val triggerAt: ZonedDateTime, val isSnooze: Boolean = false) {
    /** When the system alarm goes off: a sunrise (also the one before a sound) starts early so that it ends at [triggerAt]. */
    val fireAt: ZonedDateTime
        get() = if (isSnooze) triggerAt else triggerAt.minus(NextAlarmCalculator.leadTime(alarm))
}

/**
 * Pure computation of when alarms fire next. All local-time math uses the zone of the `now`
 * argument.
 *
 * Rules:
 * - Disabled alarms never fire from their schedule. A pending snooze still fires even if the alarm was
 *   disabled meanwhile (a one-time alarm disables itself when it fires, then may be snoozed); callers
 *   clear the snooze when the user switches the alarm off (see [AlarmStateMachine.onDisabled]).
 * - Repeating alarms fire at hour:minute local time on the chosen weekdays; an empty day set never fires.
 * - A time that is not strictly after `now` moves to the next valid day.
 * - DST: a local time in the spring-forward gap shifts forward by the gap length; an ambiguous time
 *   in the fall-back overlap fires once, at the earlier offset ([ZonedDateTime.of] semantics).
 * - A one-time alarm in the past yields null.
 * - A passed occurrence (one skipped by [AlarmStateMachine.dismissNext], or whose sunrise has started, see
 *   `AlarmFiring`), and every one before it, is passed over and the following one is returned.
 * - A snooze later than `now` competes with the schedule; the earlier wins.
 * - Every scheduled occurrence fires [leadTime] (its sunrise's ramp length) before its alarm time, so the
 *   screen is fully bright at the alarm time; "earlier" compares these fire times ([UpcomingAlarm.fireAt]).
 *   An occurrence is upcoming while its alarm time is after `now`, even if its fire time has passed (an
 *   alarm saved or switched on partway into its sunrise window): it fires at once, with the sunrise already
 *   partway through, and still rings at its alarm time. Once a sunrise has started its occurrence is recorded
 *   as passed; a sound alarm's ring at the alarm time is then pending like a snooze (see `AlarmFiring`).
 */
object NextAlarmCalculator {
    private const val SEARCH_DAYS = 15L

    /** How long before its alarm time a scheduled occurrence of [alarm] fires: its sunrise ramp. */
    fun leadTime(alarm: Alarm): Duration = when (val wake = alarm.wake) {
        is WakeMethod.Sunrise -> Duration.ofMinutes(wake.clampedRampMinutes.toLong())
        is WakeMethod.Sound -> Duration.ofMinutes(wake.clampedSunriseMinutes.toLong())
    }

    /**
     * Next scheduled (non-snooze) occurrence whose alarm time is strictly after [now] and after [passed] (the
     * last occurrence skipped or already fired), or null. Its fire time may already be past.
     */
    fun nextOccurrence(alarm: Alarm, now: ZonedDateTime, passed: Instant? = null): ZonedDateTime? {
        if (!alarm.enabled) return null
        val zone = now.zone
        val today = now.toLocalDate()
        fun valid(candidate: ZonedDateTime) =
            candidate.toInstant().isAfter(now.toInstant()) && (passed == null || candidate.toInstant().isAfter(passed))
        return when (val schedule = alarm.schedule) {
            is AlarmSchedule.OneTime ->
                ZonedDateTime.of(schedule.date, alarm.time, zone).takeIf(::valid)
            is AlarmSchedule.Repeating -> {
                if (schedule.days.isEmpty()) return null
                // Start one day back: a gap-shifted time or zone quirk could still land after now.
                (-1L..SEARCH_DAYS).asSequence()
                    .map { today.plusDays(it) }
                    .filter { it.dayOfWeek in schedule.days }
                    .map { ZonedDateTime.of(it, alarm.time, zone) }
                    .firstOrNull(::valid)
            }
        }
    }

    /**
     * Next trigger for one alarm, considering its passed occurrence ([skipped], see `RuntimeState.skippedOccurrences`)
     * and snooze. Null when nothing is pending.
     */
    fun nextForAlarm(
        alarm: Alarm,
        now: ZonedDateTime,
        skipped: Map<String, Instant> = emptyMap(),
        snoozes: Map<String, Instant> = emptyMap(),
    ): UpcomingAlarm? {
        val scheduled = nextOccurrence(alarm, now, skipped[alarm.id])?.let { UpcomingAlarm(alarm, it, false) }
        val snooze = snoozes[alarm.id]?.takeIf { it.isAfter(now.toInstant()) }
            ?.let { UpcomingAlarm(alarm, it.atZone(now.zone), true) }
        return listOfNotNull(snooze, scheduled).minByOrNull { it.fireAt.toInstant() }
    }

    /** Next trigger of every alarm that has one, sorted by fire time, soonest first. */
    fun upcomingAll(
        alarms: List<Alarm>,
        now: ZonedDateTime,
        skipped: Map<String, Instant> = emptyMap(),
        snoozes: Map<String, Instant> = emptyMap(),
    ): List<UpcomingAlarm> =
        alarms.mapNotNull { nextForAlarm(it, now, skipped, snoozes) }.sortedBy { it.fireAt.toInstant() }

    /** The overall next alarm to fire, or null. */
    fun next(
        alarms: List<Alarm>,
        now: ZonedDateTime,
        skipped: Map<String, Instant> = emptyMap(),
        snoozes: Map<String, Instant> = emptyMap(),
    ): UpcomingAlarm? = upcomingAll(alarms, now, skipped, snoozes).firstOrNull()
}
