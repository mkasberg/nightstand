package com.mkasberg.nightstand.alarm

import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import java.time.Instant
import java.time.ZonedDateTime

/** The next time an [alarm] will fire; [isSnooze] when that is a snooze wake-up rather than its schedule. */
data class UpcomingAlarm(val alarm: Alarm, val triggerAt: ZonedDateTime, val isSnooze: Boolean = false)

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
 * - A skipped occurrence (see [AlarmStateMachine.dismissNext]) is passed over and the following one is
 *   returned.
 * - A snooze later than `now` competes with the schedule; the earlier wins.
 */
object NextAlarmCalculator {
    private const val SEARCH_DAYS = 15L

    /** Next scheduled (non-snooze) occurrence strictly after [now], or null. */
    fun nextOccurrence(alarm: Alarm, now: ZonedDateTime, skipped: Instant? = null): ZonedDateTime? {
        if (!alarm.enabled) return null
        val zone = now.zone
        val today = now.toLocalDate()
        fun valid(candidate: ZonedDateTime) =
            candidate.toInstant().isAfter(now.toInstant()) && (skipped == null || candidate.toInstant().isAfter(skipped))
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

    /** Next trigger for one alarm, considering its skip and snooze. Null when nothing is pending. */
    fun nextForAlarm(
        alarm: Alarm,
        now: ZonedDateTime,
        skipped: Map<String, Instant> = emptyMap(),
        snoozes: Map<String, Instant> = emptyMap(),
    ): UpcomingAlarm? {
        val scheduled = nextOccurrence(alarm, now, skipped[alarm.id])?.let { UpcomingAlarm(alarm, it, false) }
        val snooze = snoozes[alarm.id]?.takeIf { it.isAfter(now.toInstant()) }
            ?.let { UpcomingAlarm(alarm, it.atZone(now.zone), true) }
        return listOfNotNull(snooze, scheduled).minByOrNull { it.triggerAt.toInstant() }
    }

    /** Next trigger of every alarm that has one, sorted soonest first. */
    fun upcomingAll(
        alarms: List<Alarm>,
        now: ZonedDateTime,
        skipped: Map<String, Instant> = emptyMap(),
        snoozes: Map<String, Instant> = emptyMap(),
    ): List<UpcomingAlarm> =
        alarms.mapNotNull { nextForAlarm(it, now, skipped, snoozes) }.sortedBy { it.triggerAt.toInstant() }

    /** The overall next alarm, or null. */
    fun next(
        alarms: List<Alarm>,
        now: ZonedDateTime,
        skipped: Map<String, Instant> = emptyMap(),
        snoozes: Map<String, Instant> = emptyMap(),
    ): UpcomingAlarm? = upcomingAll(alarms, now, skipped, snoozes).firstOrNull()
}
