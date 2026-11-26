package com.mkasberg.nightstand.alarm

import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.RuntimeState
import java.time.Instant
import java.time.ZonedDateTime

/** What to hand to AlarmManager: fire [alarmId] at [triggerAt] (a sunrise's start, not its alarm time). */
data class ScheduleTarget(val alarmId: String, val triggerAt: Instant, val isSnooze: Boolean)

/** Decides which single system alarm should exist, given the stored alarms and runtime state. */
object AlarmScheduling {
    /** The overall next alarm (schedules, snoozes, skipped occurrences considered), or null to cancel. */
    fun target(alarms: List<Alarm>, state: RuntimeState, now: ZonedDateTime): ScheduleTarget? =
        NextAlarmCalculator.next(alarms, now, state.skippedOccurrences, state.snoozedUntil)
            ?.let { ScheduleTarget(it.alarm.id, it.fireAt.toInstant(), it.isSnooze) }
}
