package com.mkasberg.nightstand.alarm

/**
 * Keeps the system alarm (AlarmManager.setAlarmClock) in line with the stored alarms. The UI calls
 * [reschedule] after every change to alarms, skips or snoozes.
 */
interface AlarmScheduler {
    fun reschedule()
}

/** Default until Phase 4. */
object NoOpAlarmScheduler : AlarmScheduler {
    // Phase 4: replace with the AlarmManager-backed scheduler in AppContainer.
    override fun reschedule() = Unit
}
