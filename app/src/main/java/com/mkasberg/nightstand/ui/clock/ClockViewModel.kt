package com.mkasberg.nightstand.ui.clock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mkasberg.nightstand.AppContainer
import com.mkasberg.nightstand.alarm.AlarmScheduler
import com.mkasberg.nightstand.alarm.AlarmStateMachine
import com.mkasberg.nightstand.alarm.NextAlarmCalculator
import com.mkasberg.nightstand.background.BackgroundChoice
import com.mkasberg.nightstand.background.BackgroundResolver
import com.mkasberg.nightstand.background.BUNDLED_BACKGROUNDS
import com.mkasberg.nightstand.background.shiftImage
import com.mkasberg.nightstand.background.shifted
import com.mkasberg.nightstand.model.BackgroundRotation
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.brightness.SunriseRamp
import com.mkasberg.nightstand.data.AlarmRepository
import com.mkasberg.nightstand.data.RuntimeStateRepository
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.format.ClockFormat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.Settings
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.night.DetectorSnapshot
import com.mkasberg.nightstand.night.NightMode
import com.mkasberg.nightstand.night.NightModePolicy
import com.mkasberg.nightstand.ui.menu.QuickMenuUiState
import com.mkasberg.nightstand.weather.Forecast
import com.mkasberg.nightstand.weather.WeatherRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/** Timing helpers for the once-a-minute clock tick. */
object ClockTicker {
    /** Milliseconds from [clock]'s now to the next minute boundary (a full minute exactly on the boundary). */
    fun millisUntilNextMinute(clock: Clock): Long = 60_000L - Math.floorMod(clock.millis(), 60_000L)

    /** Update period while a sunrise ramp animates the overlay. */
    const val RAMP_TICK_MILLIS = 1_000L
}

/**
 * State of the clock screen and its quick menu. Decides day vs night with [NightModePolicy] from the settings,
 * the persisted override, the schedule and an optional light-sensor snapshot (fed by the activity).
 */
class ClockViewModel(
    private val settingsRepository: SettingsRepository,
    private val alarmRepository: AlarmRepository,
    private val runtimeRepository: RuntimeStateRepository,
    private val weatherRepository: WeatherRepository,
    private val nightPolicy: NightModePolicy,
    private val backgroundResolver: BackgroundResolver,
    private val clock: Clock,
    private val alarmScheduler: AlarmScheduler,
    private val menuTimeoutSeconds: Int = MENU_TIMEOUT_SECONDS,
) : ViewModel() {

    constructor(c: AppContainer) : this(
        c.settingsRepository, c.alarmRepository, c.runtimeStateRepository, c.weatherRepository,
        c.nightModePolicy, c.backgroundResolver, c.clock, c.alarmScheduler,
    )

    private val _now = MutableStateFlow(ZonedDateTime.now(clock))
    private val sensor = MutableStateFlow<DetectorSnapshot?>(null)
    private val ramp = MutableStateFlow<SunriseRamp?>(null)

    /** Seconds until the quick menu closes itself; null while it is closed. */
    private val menuSecondsLeft = MutableStateFlow<Int?>(null)
    private var menuJob: Job? = null

    private data class Inputs(
        val settings: Settings,
        val alarms: List<Alarm>,
        val runtime: RuntimeState,
        val now: ZonedDateTime,
        val sensor: DetectorSnapshot?,
        val ramp: SunriseRamp?,
        val forecast: Forecast?,
    ) {
        val alarmAfter: (ZonedDateTime) -> ZonedDateTime? =
            { t -> NextAlarmCalculator.next(alarms, t, runtime.skippedOccurrences)?.fireAt }

        /** Like [alarmAfter], counting only alarms that make a sound. */
        val audibleAlarmAfter: (ZonedDateTime) -> ZonedDateTime? =
            { t -> NextAlarmCalculator.next(alarms.filter { it.wake is WakeMethod.Sound }, t, runtime.skippedOccurrences)?.fireAt }
    }

    private val inputs = combine(
        listOf(
            settingsRepository.settings, alarmRepository.alarms, runtimeRepository.state, _now, sensor, ramp,
            weatherRepository.forecast,
        ),
    ) { v ->
        @Suppress("UNCHECKED_CAST")
        Inputs(
            v[0] as Settings, v[1] as List<Alarm>, v[2] as RuntimeState, v[3] as ZonedDateTime,
            v[4] as DetectorSnapshot?, v[5] as SunriseRamp?, v[6] as Forecast?,
        )
    }

    /** The clock screen's state; null until the first values are loaded. */
    val uiState: StateFlow<ClockUiState?> = inputs.map { toUi(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The background the settings and date call for, before any swiping. */
    private val baseBackground: StateFlow<BackgroundChoice?> =
        combine(settingsRepository.settings, _now.map { it.toLocalDate() }.distinctUntilChanged()) { s, d ->
            backgroundResolver.resolve(d, s)
        }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Pictures swiped past, and the base choice they apply to (a new base, e.g. the next day, drops them). */
    private val backgroundShift = MutableStateFlow<Pair<BackgroundChoice?, Int>>(null to 0)

    /** Which picture to show behind the clock (and the ringing screen). */
    val background: StateFlow<BackgroundChoice?> = combine(baseBackground, backgroundShift) { base, (shiftBase, steps) ->
        if (base != null && base == shiftBase && steps != 0) base.shifted(steps) else base
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The quick menu, or null while it is closed. */
    val menu: StateFlow<QuickMenuUiState?> = combine(menuSecondsLeft, inputs) { left, i ->
        left?.let { toMenu(i, it) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            while (true) {
                _now.value = ZonedDateTime.now(clock)
                weatherRepository.expireIfStale()
                delay(if (ramp.value != null) ClockTicker.RAMP_TICK_MILLIS else ClockTicker.millisUntilNextMinute(clock))
            }
        }
        // Location changes are fetched by WeatherRefresher; a unit change only re-maps the last fetch.
        viewModelScope.launch {
            settingsRepository.settings.map { it.temperatureUnit }.distinctUntilChanged().collect { unit ->
                weatherRepository.changeUnit(unit)
            }
        }
    }

    // ---- inputs from the system layer ----

    /** Feed the detector's snapshot from the light sensor; null when the sensor is unavailable. */
    fun onLightSensorSnapshot(snapshot: DetectorSnapshot?) {
        sensor.value = snapshot
    }

    /** Set while a sunrise alarm is brightening the screen; null otherwise. */
    fun onSunriseRamp(r: SunriseRamp?) {
        ramp.value = r
        _now.value = ZonedDateTime.now(clock)
    }

    /** The system time or time zone changed: show the new time and date right away. */
    fun onTimeChanged() {
        _now.value = ZonedDateTime.now(clock)
    }

    /**
     * Swipe on the clock: show the picture [steps] along (positive = next). A single bundled picture is saved
     * to the settings; with daily rotation or a device folder the shift lasts until the base choice changes.
     */
    fun cycleBackground(steps: Int) {
        viewModelScope.launch {
            val s = settingsRepository.get()
            val source = s.background
            if (source is BackgroundSource.Bundled && s.rotation == BackgroundRotation.NEVER) {
                val next = shiftImage(BUNDLED_BACKGROUNDS, source.name, steps)!!
                settingsRepository.update { it.copy(background = BackgroundSource.Bundled(next)) }
            } else {
                val base = baseBackground.value ?: return@launch
                val (shiftBase, cur) = backgroundShift.value
                backgroundShift.value = base to (if (shiftBase == base) cur + steps else steps)
            }
        }
    }

    // ---- quick menu ----

    fun openMenu() {
        menuSecondsLeft.value = menuTimeoutSeconds
        menuJob?.cancel()
        menuJob = viewModelScope.launch {
            while (true) {
                delay(1_000)
                val left = (menuSecondsLeft.value ?: return@launch) - 1
                if (left <= 0) {
                    menuSecondsLeft.value = null
                    return@launch
                }
                menuSecondsLeft.value = left
            }
        }
    }

    fun closeMenu() {
        menuJob?.cancel()
        menuSecondsLeft.value = null
    }

    /** Any touch inside the menu restarts the 10-second countdown. */
    fun onMenuInteraction() {
        if (menuSecondsLeft.value != null) menuSecondsLeft.value = menuTimeoutSeconds
    }

    /** "Dismiss next": skip the next alarm once, persist, and hold day mode. */
    fun dismissNext() {
        closeMenu()
        viewModelScope.launch {
            val now = ZonedDateTime.now(clock)
            val alarms = alarmRepository.getAll()
            runtimeRepository.update { cur ->
                val dismissed = AlarmStateMachine.dismissNext(alarms, now, cur) ?: return@update cur
                dismissed.first.copy(nightOverride = nightPolicy.forceDay(now.toInstant()))
            }
            alarmScheduler.reschedule()
        }
    }

    /**
     * "Night mode now" / "Day mode now": force the other mode, persisted. During a sunrise ramp it
     * cancels the ramp and goes back to night (see [nightAfterSunrise]).
     */
    fun toggleNightMode() {
        closeMenu()
        viewModelScope.launch {
            val i = currentInputs()
            val now = ZonedDateTime.now(clock)
            val sunrise = rampActive(i)
            if (sunrise != null) {
                val override = nightAfterSunrise(i.copy(now = now), sunrise)
                ramp.value = null
                runtimeRepository.update { it.copy(nightOverride = override, sunrise = null) }
                return@launch
            }
            val override = if (decide(i).mode == NightMode.NIGHT) {
                nightPolicy.forceDay(now.toInstant())
            } else {
                nightPolicy.forceNight(now, i.settings, i.alarmAfter)
            }
            runtimeRepository.update { it.copy(nightOverride = override) }
        }
    }

    /**
     * Night after cancelling [sunrise]: silent alarms no longer end it. It lasts until the next sound alarm
     * if one fires within 24 hours, else until the fixed night end after the sunrise's alarm time (or,
     * with the light sensor, until the room gets light).
     */
    private fun nightAfterSunrise(i: Inputs, sunrise: SunriseRamp): NightOverride {
        val sound = i.audibleAlarmAfter(i.now)?.takeIf { Duration.between(i.now, it) <= Duration.ofHours(24) }
        val until = sound ?: nightPolicy.nightEnd(sunrise.endAt.atZone(i.now.zone), i.settings) { null }
        return NightOverride.forceNight(i.now.toInstant(), until.toInstant())
    }

    // ---- internals ----

    private suspend fun currentInputs() = Inputs(
        settingsRepository.get(), alarmRepository.getAll(), runtimeRepository.get(), ZonedDateTime.now(clock),
        sensor.value, ramp.value, weatherRepository.forecast.value,
    )

    private fun decide(i: Inputs) = nightPolicy.decide(i.now, i.settings, i.runtime.nightOverride, i.sensor, i.alarmAfter)

    private fun rampActive(i: Inputs): SunriseRamp? = i.ramp?.takeUnless { it.isFinished(i.now.toInstant()) }

    private fun toUi(i: Inputs): ClockUiState {
        val ramp = rampActive(i)
        val decision = decide(i)
        if (decision.overrideExpired) {
            viewModelScope.launch { runtimeRepository.update { it.copy(nightOverride = null) } }
        }
        val night = ramp == null && decision.mode == NightMode.NIGHT
        val s = i.settings
        val next = NextAlarmCalculator.next(i.alarms, i.now, i.runtime.skippedOccurrences, i.runtime.snoozedUntil)
        return ClockUiState(
            time = ClockFormat.time(i.now.toLocalTime(), s.use24Hour),
            date = ClockFormat.date(i.now.toLocalDate()),
            nextAlarm = next?.takeIf { s.showNextAlarm }?.let { ClockFormat.nextAlarm(it.triggerAt, s.use24Hour) },
            forecast = i.forecast,
            night = night,
            nightOutline = s.nightOutline,
            darkenOverlay = s.darkenOverlay,
            sunriseOverlayAlpha = ramp?.overlayAlpha(i.now.toInstant()) ?: 0f,
            drift = PixelShift.offset(i.now.toInstant(), if (night) PixelShift.NIGHT else PixelShift.DAY),
        )
    }

    private fun toMenu(i: Inputs, secondsLeft: Int): QuickMenuUiState {
        val s = i.settings
        val next = NextAlarmCalculator.next(i.alarms, i.now, i.runtime.skippedOccurrences, i.runtime.snoozedUntil)
        val day = i.now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        return QuickMenuUiState(
            title = "${ClockFormat.timeString(i.now.toLocalTime(), s.use24Hour)} · $day",
            dismissNextLabel = next?.let { ClockFormat.nextAlarm(it.triggerAt, s.use24Hour) },
            night = decide(i).mode == NightMode.NIGHT && rampActive(i) == null,
            closesInSeconds = secondsLeft,
        )
    }

    companion object {
        const val MENU_TIMEOUT_SECONDS = 10
    }
}
