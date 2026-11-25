package com.mkasberg.nightstand.alarm

/**
 * Keeps the system alarm (AlarmManager.setAlarmClock) in line with the stored alarms. The UI calls
 * [reschedule] after every change to alarms, skips or snoozes.
 */
interface AlarmScheduler {
    fun reschedule()

    /** Like [reschedule] but returns when done; for receivers that must finish before the process may stop. */
    suspend fun rescheduleNow() = reschedule()
}

/** Does nothing; for previews and tests. The app uses [AndroidAlarmScheduler]. */
object NoOpAlarmScheduler : AlarmScheduler {
    override fun reschedule() = Unit
}
