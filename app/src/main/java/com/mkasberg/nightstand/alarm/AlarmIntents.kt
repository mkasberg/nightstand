package com.mkasberg.nightstand.alarm

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.mkasberg.nightstand.MainActivity

/** Intent actions and extras shared by the receivers, the service and the activity. */
object AlarmIntents {
    const val EXTRA_ALARM_ID = "com.mkasberg.nightstand.ALARM_ID"
    const val EXTRA_IS_SNOOZE = "com.mkasberg.nightstand.IS_SNOOZE"

    /** Epoch millis of a scheduled fire's alarm time (absent for a snooze). */
    const val EXTRA_OCCURRENCE = "com.mkasberg.nightstand.OCCURRENCE"
    const val ACTION_FIRE = "com.mkasberg.nightstand.FIRE"
    const val ACTION_SNOOZE = "com.mkasberg.nightstand.SNOOZE"
    const val ACTION_DISMISS = "com.mkasberg.nightstand.DISMISS"

    /** Opens the clock; with [alarmId] the activity checks whether that alarm is ringing. */
    fun mainActivity(context: Context, alarmId: String? = null, requestCode: Int = 0): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (alarmId != null) intent.putExtra(EXTRA_ALARM_ID, alarmId)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
