package com.mkasberg.nightstand

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.mkasberg.nightstand.alarm.AlarmRinger
import com.mkasberg.nightstand.alarm.AlarmScheduler
import com.mkasberg.nightstand.alarm.AndroidAlarmScheduler
import com.mkasberg.nightstand.background.BackgroundResolver
import com.mkasberg.nightstand.background.DefaultBackgroundResolver
import com.mkasberg.nightstand.data.AlarmRepository
import com.mkasberg.nightstand.data.RuntimeStateRepository
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.night.NightModePolicy
import com.mkasberg.nightstand.sound.SoundPlayer
import com.mkasberg.nightstand.sound.SoundPreview
import com.mkasberg.nightstand.system.EventLog
import com.mkasberg.nightstand.system.FileEventLog
import com.mkasberg.nightstand.system.WeatherRefresher
import com.mkasberg.nightstand.ui.ringing.AlarmController
import com.mkasberg.nightstand.weather.GeocodingClient
import com.mkasberg.nightstand.weather.NwsClient
import com.mkasberg.nightstand.weather.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.time.Clock
import java.util.concurrent.TimeUnit

/**
 * Manual dependency container, one per process. [clock] is injectable so tests can control time; by
 * default it follows the device's current time zone.
 */
class AppContainer(
    val appContext: Context,
    val clock: Clock = DefaultZoneClock,
) {
    /** True while the activity is started (on screen); read by the alarm service. */
    @Volatile var uiVisible: Boolean = false

    /** Background work (database, scheduling, weather). */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Main-thread work that must outlive any screen (the ringing alarm and its sound). */
    val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val dataStore: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create { appContext.preferencesDataStoreFile("nightstand") }
    }
    val alarmRepository by lazy {
        AlarmRepository(dataStore, firstInstallAlarms = listOf(Alarm.FIRST_INSTALL_SUNRISE))
    }
    val settingsRepository by lazy { SettingsRepository(dataStore) }
    val runtimeStateRepository by lazy { RuntimeStateRepository(dataStore) }

    val alarmScheduler: AlarmScheduler by lazy {
        AndroidAlarmScheduler(appContext, alarmRepository, runtimeStateRepository, clock, applicationScope)
    }

    /** Ringing sound, timeout, snooze and dismiss; also the [AlarmController] of the ringing screen. */
    val alarmRinger by lazy {
        AlarmRinger(
            appContext, alarmRepository, settingsRepository, runtimeStateRepository, alarmScheduler, clock,
            mainScope, SoundPlayer(appContext, mainScope), eventLog,
        )
    }
    val alarmController: AlarmController get() = alarmRinger

    val soundPreview by lazy { SoundPreview(SoundPlayer(appContext, mainScope), settingsRepository, mainScope) }

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    val geocodingClient by lazy { GeocodingClient(httpClient) }
    val nwsClient by lazy { NwsClient(httpClient, NwsClient.userAgentFor(versionName())) }
    val weatherRepository by lazy { WeatherRepository(nwsClient, clock) }

    /**
     * Night/day changes and light samples, in the app's external files folder so adb can pull it:
     * `/sdcard/Android/data/com.mkasberg.nightstand/files/nightstand-events.log`.
     */
    val eventLog: EventLog by lazy { FileEventLog(appContext.getExternalFilesDir(null) ?: appContext.filesDir, clock) }

    val nightModePolicy = NightModePolicy()
    val backgroundResolver: BackgroundResolver = DefaultBackgroundResolver()

    /** Called once from the Application: schedules the next alarm and starts the weather refresh. */
    fun start() {
        alarmScheduler.reschedule()
        WeatherRefresher(appContext, weatherRepository, settingsRepository, applicationScope).start()
    }

    private fun versionName(): String =
        runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName }
            .getOrNull() ?: "0"
}
