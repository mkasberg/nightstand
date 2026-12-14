package com.mkasberg.nightstand.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.mkasberg.nightstand.NightstandApplication
import com.mkasberg.nightstand.R
import com.mkasberg.nightstand.model.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Foreground service for a firing alarm: shows the high-importance alarm notification (with a full-screen
 * intent that turns the screen on and opens the clock), holds a wake lock, and lets [AlarmRinger] do the work.
 * A silent sunrise only needs the screen turned on, so its service ends shortly after.
 */
class AlarmService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null
    private var job: Job? = null

    /** The clock is on screen: show a quiet notification instead of a heads-up one over the ringing screen. */
    private var uiVisible = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as NightstandApplication).container
        uiVisible = container.uiVisible
        val id = intent?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID)
        when (intent?.action) {
            AlarmIntents.ACTION_SNOOZE -> {
                // Must still satisfy startForegroundService if the system started us for this.
                startForeground(NOTIFICATION_ID, notification(null, id, getString(R.string.notification_alarm)))
                if (id != null) container.alarmRinger.snooze(id)
                return START_NOT_STICKY
            }
            AlarmIntents.ACTION_DISMISS -> {
                startForeground(NOTIFICATION_ID, notification(null, id, getString(R.string.notification_alarm)))
                if (id != null) container.alarmRinger.dismiss(id)
                return START_NOT_STICKY
            }
        }
        if (id == null) {
            startForeground(NOTIFICATION_ID, notification(null, null, getString(R.string.notification_alarm)))
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, notification(id, id, getString(R.string.notification_alarm)))
        if (wakeLock == null) {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nightstand:alarm").apply {
                acquire(Settings.RING_TIMEOUT_MINUTES * 60_000L + 30_000L)
            }
        }
        job?.cancel()
        job = scope.launch {
            val occurrence = intent.takeIf { it.hasExtra(AlarmIntents.EXTRA_OCCURRENCE) }
                ?.let { Instant.ofEpochMilli(it.getLongExtra(AlarmIntents.EXTRA_OCCURRENCE, 0L)) }
            val outcome = container.alarmRinger.fire(id, intent.getBooleanExtra(AlarmIntents.EXTRA_IS_SNOOZE, false), occurrence)
            when (outcome) {
                AlarmRinger.Outcome.Ignored -> stopSelf()
                is AlarmRinger.Outcome.Ringing -> notify(notification(id, id, outcome.label.ifBlank { getString(R.string.notification_alarm) }))
                is AlarmRinger.Outcome.Sunrise -> {
                    notify(notification(null, id, outcome.label.ifBlank { getString(R.string.notification_sunrise) }))
                    // Keep the notification (and its full-screen launch) a moment, then let go.
                    delay(SUNRISE_SERVICE_MILLIS)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun notify(n: Notification) = getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, n)

    /** [actionsFor] non-null adds Snooze and Dismiss; the full-screen intent always opens the clock. */
    private fun notification(actionsFor: String?, alarmId: String?, text: String): Notification {
        ensureChannels(this)
        val open = AlarmIntents.mainActivity(this, alarmId, requestCode = 10)
        val b = NotificationCompat.Builder(this, if (uiVisible) ACTIVE_CHANNEL_ID else CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notification)
            .setContentTitle(getString(R.string.notification_alarm))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
        // Over a dark or locked screen the full-screen intent turns it on and opens the clock.
        if (!uiVisible) b.setFullScreenIntent(open, true)
        if (actionsFor != null) {
            b.addAction(0, getString(R.string.notification_snooze), actionIntent(AlarmIntents.ACTION_SNOOZE, actionsFor, 11))
            b.addAction(0, getString(R.string.notification_dismiss), actionIntent(AlarmIntents.ACTION_DISMISS, actionsFor, 12))
        }
        return b.build()
    }

    private fun actionIntent(action: String, alarmId: String, requestCode: Int): PendingIntent =
        PendingIntent.getForegroundService(
            this, requestCode,
            Intent(this, AlarmService::class.java).setAction(action).putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "alarms"
        const val ACTIVE_CHANNEL_ID = "alarms_active"
        private const val NOTIFICATION_ID = 1
        private const val SUNRISE_SERVICE_MILLIS = 15_000L

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(ACTIVE_CHANNEL_ID, "Alarm ringing on screen", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown while an alarm rings and the clock is already on screen"
                    setSound(null, null)
                    enableVibration(false)
                },
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Ringing alarms"
                    setSound(null, null) // the app plays its own sound
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
    }
}
