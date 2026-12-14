package com.mkasberg.nightstand.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/** The system alarm went off: hand over to the foreground [AlarmService]. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) ?: return
        val service = Intent(context, AlarmService::class.java)
            .setAction(AlarmIntents.ACTION_FIRE)
            .putExtra(AlarmIntents.EXTRA_ALARM_ID, id)
            .putExtra(AlarmIntents.EXTRA_IS_SNOOZE, intent.getBooleanExtra(AlarmIntents.EXTRA_IS_SNOOZE, false))
        if (intent.hasExtra(AlarmIntents.EXTRA_OCCURRENCE)) {
            service.putExtra(AlarmIntents.EXTRA_OCCURRENCE, intent.getLongExtra(AlarmIntents.EXTRA_OCCURRENCE, 0L))
        }
        ContextCompat.startForegroundService(context, service)
    }
}
