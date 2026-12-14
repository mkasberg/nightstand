package com.mkasberg.nightstand.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.mkasberg.nightstand.data.AlarmRepository
import com.mkasberg.nightstand.data.RuntimeStateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Keeps exactly one `AlarmManager.setAlarmClock` entry: the overall next alarm (see [AlarmScheduling]).
 * Its show intent opens the clock; its operation is a broadcast to [AlarmReceiver].
 */
class AndroidAlarmScheduler(
    private val context: Context,
    private val alarms: AlarmRepository,
    private val runtime: RuntimeStateRepository,
    private val clock: Clock,
    private val scope: CoroutineScope,
) : AlarmScheduler {
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val mutex = Mutex()

    /** Schedules in the background, in call order (each run reads the newest data). */
    override fun reschedule() {
        scope.launch(Dispatchers.Default) { rescheduleNow() }
    }

    /** Recomputes and replaces the system alarm; returns when done (for receivers using goAsync). */
    override suspend fun rescheduleNow(): Unit = mutex.withLock {
        val now = ZonedDateTime.now(clock)
        val target = AlarmScheduling.target(alarms.getAll(), runtime.get(), now)
        if (target == null) {
            manager.cancel(operation(null, false, null, PendingIntent.FLAG_UPDATE_CURRENT))
            Log.i(TAG, "no alarm scheduled")
        } else {
            val info = AlarmManager.AlarmClockInfo(target.triggerAt.toEpochMilli(), AlarmIntents.mainActivity(context, requestCode = SHOW_REQUEST))
            manager.setAlarmClock(info, operation(target.alarmId, target.isSnooze, target.occurrence, PendingIntent.FLAG_UPDATE_CURRENT))
            Log.i(TAG, "scheduled ${target.alarmId} at ${target.triggerAt} snooze=${target.isSnooze} occurrence=${target.occurrence}")
        }
    }

    private fun operation(alarmId: String?, isSnooze: Boolean, occurrence: Instant?, flags: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(AlarmIntents.ACTION_FIRE)
        if (alarmId != null) intent.putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId).putExtra(AlarmIntents.EXTRA_IS_SNOOZE, isSnooze)
        if (occurrence != null) intent.putExtra(AlarmIntents.EXTRA_OCCURRENCE, occurrence.toEpochMilli())
        return PendingIntent.getBroadcast(context, FIRE_REQUEST, intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    private companion object {
        const val TAG = "AlarmScheduler"
        const val FIRE_REQUEST = 1
        const val SHOW_REQUEST = 2
    }
}
