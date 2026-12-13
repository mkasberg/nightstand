package com.mkasberg.nightstand.alarm

import com.mkasberg.nightstand.model.RuntimeState
import java.time.Duration
import java.time.Instant

/**
 * The alarm that has the ringing screen: [alarmId] rings now when [snoozedUntil] is null, otherwise it is
 * snoozed until then (and can still be dismissed from the ringing screen).
 */
data class AlarmTakeover(val alarmId: String, val snoozedUntil: Instant? = null)

object AlarmTakeovers {
    /**
     * A snooze keeps the screen this long past its end, so the clock does not flash up in the moment before
     * the alarm rings again; a stale snooze (the ring never came) lets the clock back after it.
     */
    val SNOOZE_GRACE: Duration = Duration.ofMinutes(1)

    /**
     * The ringing alarm, else the snoozed alarm that rings again first, else null. Only snoozes the user
     * chose count, not the ring pending after a sound alarm's sunrise; [alarmIds] are the alarms that exist.
     */
    fun current(ringingAlarmId: String?, state: RuntimeState, alarmIds: Set<String>, now: Instant): AlarmTakeover? {
        if (ringingAlarmId != null) return AlarmTakeover(ringingAlarmId)
        return state.snoozedAlarms
            .filter { it in alarmIds }
            .mapNotNull { id -> state.snoozedUntil[id]?.let { AlarmTakeover(id, it) } }
            .filter { now.isBefore(it.snoozedUntil!!.plus(SNOOZE_GRACE)) }
            .minByOrNull { it.snoozedUntil!! }
    }
}
