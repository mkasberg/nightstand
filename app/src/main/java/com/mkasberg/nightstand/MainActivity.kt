package com.mkasberg.nightstand

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mkasberg.nightstand.alarm.AlarmIntents
import com.mkasberg.nightstand.alarm.AlarmTakeover
import com.mkasberg.nightstand.alarm.AlarmTakeovers
import com.mkasberg.nightstand.brightness.SunriseRamp
import com.mkasberg.nightstand.brightness.WindowBrightness
import com.mkasberg.nightstand.system.LightSensorMonitor
import com.mkasberg.nightstand.system.autoBrightnessEstimate
import com.mkasberg.nightstand.system.requestBatteryOptimizationExemptionOnce
import com.mkasberg.nightstand.ui.clock.ClockViewModel
import com.mkasberg.nightstand.ui.nav.NightstandApp
import com.mkasberg.nightstand.ui.nav.SystemActions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The only activity: the home screen. It shows the clock, settings and the ringing screen, and bridges
 * the Android system to them: light sensor (logged only), window brightness, file pickers, time changes, volume keys.
 */
class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer
    private lateinit var light: LightSensorMonitor

    private val clockViewModel: ClockViewModel by viewModels {
        viewModelFactory { initializer { ClockViewModel(container) } }
    }

    /**
     * Id of the alarm that is ringing, or null. While set, the ringing screen replaces the clock and the
     * volume keys snooze. Follows `AlarmRinger.ringingAlarmId`; the launching intent confirms it.
     */
    var ringingAlarmId: String? by mutableStateOf(null)
        private set

    /** The alarm that has the ringing screen: [ringingAlarmId], or one that is snoozed (see [AlarmTakeovers]). */
    private val alarmTakeover = MutableStateFlow<AlarmTakeover?>(null)

    private val onClockScreen = MutableStateFlow(true)
    private val activeRamp = MutableStateFlow<SunriseRamp?>(null)

    private var onFolderPicked: ((String) -> Unit)? = null
    private var onSoundFilePicked: ((String) -> Unit)? = null

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            persistReadPermission(uri)
            onFolderPicked?.invoke(uri.toString())
        }
        onFolderPicked = null
    }
    private val soundPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            persistReadPermission(uri)
            onSoundFilePicked?.invoke(uri.toString())
        }
        onSoundFilePicked = null
    }

    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            clockViewModel.onTimeChanged()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // An alarm must light the screen and show over the lock screen (also set in the manifest).
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        container = (application as NightstandApplication).container
        light = LightSensorMonitor(this, clockViewModel::onLux)

        observeRinging()
        observeSunrise()
        observeWhileStarted()
        handleIntent(intent)

        setContent {
            NightstandApp(
                container = container,
                system = SystemActions(
                    onOtherApps = { launchOtherApps(this) },
                    onPickFolder = { callback ->
                        onFolderPicked = callback
                        folderPicker.launch(null)
                    },
                    onPickSoundFile = { callback ->
                        onSoundFilePicked = callback
                        soundPicker.launch(arrayOf("audio/*"))
                    },
                    onPreviewSound = container.soundPreview::toggle,
                    onStopPreview = container.soundPreview::stop,
                ),
                alarm = alarmTakeover.collectAsState().value,
                clockViewModel = clockViewModel,
                onClockScreen = { onClockScreen.value = it },
            )
        }
        requestBatteryOptimizationExemptionOnce(this) { startActivity(it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** The alarm notification's full-screen intent names the ringing alarm; trust it only while it rings. */
    private fun handleIntent(intent: Intent?) {
        val id = intent?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) ?: return
        if (container.alarmRinger.ringingAlarmId.value == id) ringingAlarmId = id
    }

    private fun observeRinging() {
        lifecycleScope.launch { container.alarmRinger.ringingAlarmId.collect { ringingAlarmId = it } }
        lifecycleScope.launch {
            // Re-checked every 15 s so a snooze whose ring never came stops holding the screen.
            val ticker = flow { while (true) { emit(Unit); delay(15_000) } }
            combine(
                container.alarmRinger.ringingAlarmId,
                container.runtimeStateRepository.state,
                container.alarmRepository.alarms,
                ticker,
            ) { ringing, state, alarms, _ ->
                AlarmTakeovers.current(ringing, state, alarms.mapTo(HashSet()) { it.id }, container.clock.instant())
            }.distinctUntilChanged().collect { alarmTakeover.value = it }
        }
    }

    /**
     * Feeds a running (persisted) sunrise ramp to the clock; resumes one after a process restart. The clock
     * records when the room gets bright, which shortens the hold; that arrives here as a new saved state.
     */
    private fun observeSunrise() {
        lifecycleScope.launch {
            container.runtimeStateRepository.state.map { it.sunrise }.distinctUntilChanged().collect { saved ->
                val ramp = saved?.let { SunriseRamp(it.startAt, it.rampMinutes, it.brightAt) }
                val now = container.clock.instant()
                if (ramp == null || ramp.isFinished(now)) {
                    setRamp(null)
                } else {
                    setRamp(ramp)
                    // collect never suspends here long: end the sunrise when its hold and fade are over.
                    launch {
                        delay(ramp.finishAt.toEpochMilli() - container.clock.millis() + 500)
                        if (activeRamp.value === ramp) setRamp(null)
                    }
                }
            }
        }
    }

    private fun setRamp(ramp: SunriseRamp?) {
        activeRamp.value = ramp
        clockViewModel.onSunriseRamp(ramp)
    }

    override fun onStart() {
        super.onStart()
        container.uiVisible = true
        light.start()
        container.eventLog.log("app", "clock on screen, light sensor ${if (light.available) "available" else "missing"}")
        registerReceiver(
            timeReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
            },
        )
        clockViewModel.onTimeChanged()
    }

    /** Runs while the activity is started: light readings for the event log, and the window brightness. */
    private fun observeWhileStarted() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    while (true) {
                        delay(LUX_LOG_MILLIS)
                        val ui = clockViewModel.uiState.value
                        val mode = when {
                            ui == null -> "?"
                            ui.sunriseActive -> "SUNRISE"
                            ui.night -> "NIGHT"
                            else -> "DAY"
                        }
                        container.eventLog.log("light", "${light.sample()} mode=$mode brightness=${window.attributes.screenBrightness}")
                    }
                }
                launch { applyBrightness() }
            }
        }
    }

    override fun onStop() {
        container.uiVisible = false
        light.stop()
        unregisterReceiver(timeReceiver)
        container.soundPreview.stop()
        super.onStop()
    }

    /** Sets the window backlight from night mode, the sunrise ramp and the screen being shown (clock, ringing or settings). */
    private suspend fun applyBrightness() {
        val ticker = flow { while (true) { emit(Unit); delay(1_000) } }
        val screen = combine(onClockScreen, alarmTakeover) { onClock, alarm -> onClock to (alarm != null) }
        combine(clockViewModel.uiState, container.settingsRepository.settings, screen, activeRamp, ticker) { ui, s, (onClock, ringing), ramp, _ ->
            WindowBrightness.value(
                onClockScreen = onClock,
                night = ui?.night == true,
                ringing = ringing,
                sensorAvailable = light.available,
                fixedBrightness = s.fallbackBrightness,
                ramp = ramp,
                now = container.clock.instant(),
                autoEstimate = autoBrightnessEstimate(this),
            )
        }.distinctUntilChanged().collect { value ->
            val lp = window.attributes
            if (lp.screenBrightness != value) {
                Log.i(TAG, "window brightness -> $value")
                lp.screenBrightness = value
                window.attributes = lp
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val id = ringingAlarmId
        if (id != null && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (event.repeatCount == 0) container.alarmController.snooze(id)
            return true // consumed: the volume must not change
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (ringingAlarmId != null && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) return true
        return super.onKeyUp(keyCode, event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersive()
    }

    private fun enterImmersive() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun persistReadPermission(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.w(TAG, "could not persist permission for $uri: $e")
        }
    }

    private companion object {
        const val TAG = "MainActivity"
        const val LUX_LOG_MILLIS = 10 * 60_000L
    }
}
