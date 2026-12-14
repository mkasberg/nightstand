package com.mkasberg.nightstand.alarm

import android.content.Context
import android.content.Intent
import android.util.Log
import com.mkasberg.nightstand.data.AlarmRepository
import com.mkasberg.nightstand.data.RuntimeStateRepository
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.sound.SoundPlayer
import com.mkasberg.nightstand.system.EventLog
import com.mkasberg.nightstand.ui.ringing.AlarmController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant

/**
 * Owns the ringing lifecycle for the whole process: applies a firing alarm, plays its sound with the
 * fade-in, enforces the 5-minute timeout and handles snooze and dismiss. [AlarmService] keeps the process
 * alive and shows the notification; the activity observes [ringingAlarmId]. Use from the main thread.
 */
class AlarmRinger(
    private val context: Context,
    private val alarms: AlarmRepository,
    private val settings: SettingsRepository,
    private val runtime: RuntimeStateRepository,
    private val scheduler: AlarmScheduler,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val player: SoundPlayer,
    private val eventLog: EventLog = EventLog.NONE,
) : AlarmController {
    private val _ringingAlarmId = MutableStateFlow<String?>(null)

    /** Id of the alarm ringing right now (sound alarms only), or null. */
    val ringingAlarmId: StateFlow<String?> = _ringingAlarmId

    private var timeoutJob: Job? = null

    /** What [fire] decided, for the service. */
    sealed interface Outcome {
        data object Ignored : Outcome
        data class Ringing(val label: String) : Outcome
        data class Sunrise(val label: String) : Outcome
    }

    /** The system alarm for [alarmId] went off; [occurrence] is a scheduled fire's alarm time, if known. */
    suspend fun fire(alarmId: String, isSnooze: Boolean, occurrence: Instant? = null): Outcome {
        val now = clock.instant()
        val alarm = alarms.getAll().firstOrNull { it.id == alarmId }
        var result: AlarmFiring.Result? = null
        runtime.update { cur ->
            AlarmFiring.fire(alarm, isSnooze, cur, now, occurrence).also { result = it }.runtime
        }
        val r = result ?: return Outcome.Ignored
        if (r.alarm != null && r.alarm != alarm) alarms.update(r.alarm)
        Log.i(TAG, "fire $alarmId snooze=$isSnooze plan=${r.plan::class.simpleName}")
        if (r.plan != AlarmFiring.Plan.Ignore) {
            eventLog.log("alarm", "${alarm?.describe()} fired snooze=$isSnooze plan=${r.plan::class.simpleName}")
        }
        val outcome = when (val plan = r.plan) {
            AlarmFiring.Plan.Ignore, is AlarmFiring.Plan.SunriseSuppressed -> Outcome.Ignored
            is AlarmFiring.Plan.Sunrise -> Outcome.Sunrise(plan.alarm.label)
            is AlarmFiring.Plan.Ring -> {
                startRinging(plan.alarm.id, plan.sound)
                Outcome.Ringing(plan.alarm.label)
            }
        }
        scheduler.rescheduleNow()
        return outcome
    }

    private suspend fun startRinging(alarmId: String, wake: WakeMethod.Sound) {
        val s = settings.get()
        stopSound()
        _ringingAlarmId.value = alarmId
        player.play(wake.sound, s.alarmVolume, s.fadeInSeconds, loop = true, maxStream = true)
        timeoutJob = scope.launch {
            delay(AlarmStateMachine.RING_TIMEOUT.toMillis())
            Log.i(TAG, "ring timeout for $alarmId")
            timeoutJob = null // finish() must not cancel this job, which is the one running it
            finish(alarmId, "timed out") { AlarmStateMachine.timeout(alarmId, it) }
        }
    }

    override fun snooze(alarmId: String) {
        scope.launch {
            val minutes = settings.get().snoozeMinutes
            val now = clock.instant()
            finish(alarmId, "snoozed") { AlarmStateMachine.snooze(alarmId, now, minutes, it) }
        }
    }

    override fun dismiss(alarmId: String) {
        scope.launch { finish(alarmId, "dismissed") { AlarmStateMachine.dismiss(alarmId, it) } }
    }

    /**
     * Stops sound and service, applies [transition] with day mode forced, persists and reschedules. Ringing
     * ends only once a snooze is saved, so the ringing screen goes straight from ringing to snoozed.
     */
    private suspend fun finish(alarmId: String, what: String, transition: (com.mkasberg.nightstand.model.RuntimeState) -> com.mkasberg.nightstand.model.RuntimeState) {
        stopSound()
        context.stopService(Intent(context, AlarmService::class.java))
        val now = clock.instant()
        val label = alarms.getAll().firstOrNull { it.id == alarmId }?.describe() ?: alarmId
        eventLog.log("alarm", "$label $what")
        try {
            runtime.update { transition(it).copy(nightOverride = NightOverride.forceDay(now, "alarm $label $what")) }
        } finally {
            _ringingAlarmId.value = null
        }
        scheduler.rescheduleNow()
    }

    private fun stopSound() {
        timeoutJob?.cancel()
        timeoutJob = null
        player.stop()
    }

    private companion object {
        const val TAG = "AlarmRinger"
    }
}
