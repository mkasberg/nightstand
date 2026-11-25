package com.mkasberg.nightstand.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mkasberg.nightstand.NightstandApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Boot, time change, time zone change and app update: the system forgot or invalidated our alarm. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as NightstandApplication).container
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                container.alarmScheduler.rescheduleNow()
            } finally {
                pending?.finish()
            }
        }
    }
}
