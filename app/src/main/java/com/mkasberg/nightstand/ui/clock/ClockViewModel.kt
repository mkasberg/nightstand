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
import com.mkasberg.nightstand.night.LightSwitch
import com.mkasberg.nightstand.night.NightMode
import com.mkasberg.nightstand.night.NightModePolicy
import com.mkasberg.nightstand.system.EventLog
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
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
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
 * State of the clock screen and its quick menu. Switches day/night from the light sensor with [LightSwitch],
 * decides the shown mode with [NightModePolicy] from that and the persisted override, and writes every change
 * of the shown mode to the [EventLog].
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
    private val eventLog: EventLog = EventLog.NONE,
    private val menuTimeoutSeconds: Int = MENU_TIMEOUT_SECONDS,
) : ViewModel() {

    constructor(c: AppContainer) : this(
        c.settingsRepository, c.alarmRepository, c.runtimeStateRepository, c.weatherRepository,
        c.nightModePolicy, c.backgroundResolver, c.clock, c.alarmScheduler, c.eventLog,
    )

    private val _now = MutableStateFlow(ZonedDateTime.now(clock))
    /** Latest ambient light reading, for the event log. */
    private var lux: Float? = null
    private val lightSwitch = LightSwitch()
    /** Waits out [LightSwitch.NIGHT_HOLD] in a steady dark room (the sensor only reports changes). */
    private var nightJob: Job? = null
    /** The light mode last saved, to skip rewriting it on every reading. */
    private var savedLightMode: NightMode? = null
    private val ramp = MutableStateFlow<SunriseRamp?>(null)

    /** Seconds until the quick menu closes itself; null while it is closed. */
    private val menuSecondsLeft = MutableStateFlow<Int?>(null)
    private var menuJob: Job? = null

    private data class Inputs(
        val settings: Settings,
        val alarms: List<Alarm>,
        val runtime: RuntimeState,
        val now: ZonedDateTime,
        val ramp: SunriseRamp?,
        val forecast: Forecast?,
    ) {
        val alarmAfter: (ZonedDateTime) -> ZonedDateTime? =
            { t -> NextAlarmCalculator.next(alarms, t, runtime.skippedOccurrences)?.fireAt }
    }

    private val inputs = combine(
        listOf(
            settingsRepository.settings, alarmRepository.alarms, runtimeRepository.state, _now, ramp,
            weatherRepository.forecast,
        ),
    ) { v ->
        @Suppress("UNCHECKED_CAST")
        Inputs(
            v[0] as Settings, v[1] as List<Alarm>, v[2] as RuntimeState, v[3] as ZonedDateTime,
            v[4] as SunriseRamp?, v[5] as Forecast?,
        )
    }

    /** The clock screen's state; null until the first values are loaded. */
    val uiState: StateFlow<ClockUiState?> = inputs.map { toUi(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The background the settings and the current hour call for, before any swiping. */
    private val baseBackground: StateFlow<BackgroundChoice?> =
        combine(
            settingsRepository.settings,
            _now.map { it.toLocalDateTime().truncatedTo(ChronoUnit.HOURS) }.distinctUntilChanged(),
        ) { s, hour ->
            backgroundResolver.resolve(hour, s)
        }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Pictures swiped past, and the base choice they apply to (a new base, e.g. the next day or hour, drops them). */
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
                weatherRepository.tick()
                val ramping = ramp.value?.let { _now.value.toInstant().isBefore(it.endAt) } == true
                delay(if (ramping) ClockTicker.RAMP_TICK_MILLIS else ClockTicker.millisUntilNextMinute(clock))
            }
        }
        logModeChanges()
        viewModelScope.launch { runtimeRepository.state.collect { savedLightMode = it.lightMode } }
        // Location changes are fetched by WeatherRefresher; a unit change only re-maps the last fetch.
        viewModelScope.launch {
            settingsRepository.settings.map { it.temperatureUnit }.distinctUntilChanged().collect { unit ->
                weatherRepository.changeUnit(unit)
            }
        }
    }

    // ---- inputs from the system layer ----

    /** An ambient light reading: may switch day/night (see [LightSwitch]); also logged next to mode changes. */
    fun onLux(value: Float) {
        lux = value
        val now = clock.instant()
        if (lightSwitch.onReading(value, now) == NightMode.DAY) saveLightMode(NightMode.DAY)
        val due = lightSwitch.nightDueAt()
        if (due == null) {
            nightJob?.cancel()
            nightJob = null
        } else if (nightJob?.isActive != true) {
            nightJob = viewModelScope.launch {
                delay(due.toEpochMilli() - clock.millis())
                if (lightSwitch.nightDue(clock.instant())) saveLightMode(NightMode.NIGHT)
            }
        }
    }

    /** Set from a sunrise's start until its fade ends (see [SunriseRamp]); null otherwise. */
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
     * to the settings; with rotation or a device folder the shift lasts until the base choice changes. A holiday
     * has one picture, so swiping does nothing then (and doesn't change the hidden usual picture).
     */
    fun cycleBackground(steps: Int) {
        viewModelScope.launch {
            val s = settingsRepository.get()
            if (backgroundResolver.resolve(ZonedDateTime.now(clock).toLocalDateTime(), s) is BackgroundChoice.ForHoliday) return@launch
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

    /** "Dismiss next": skip the next alarm once and persist. Day/night stays as it is. */
    fun dismissNext() {
        closeMenu()
        viewModelScope.launch {
            val now = ZonedDateTime.now(clock)
            val alarms = alarmRepository.getAll()
            runtimeRepository.update { cur -> AlarmStateMachine.dismissNext(alarms, now, cur)?.first ?: cur }
            alarmScheduler.reschedule()
        }
    }

    /**
     * "Night mode now" / "Day mode now": force the other mode, persisted. Night lasts until the next alarm.
     * During a sunrise ramp it cancels the ramp and goes back to night; the ramp's own alarm has already
     * fired, so that night lasts until the alarm after it.
     */
    fun toggleNightMode() {
        closeMenu()
        viewModelScope.launch {
            val i = currentInputs()
            val now = ZonedDateTime.now(clock)
            if (rampActive(i) != null) {
                val override = nightPolicy.forceNight(now, i.alarmAfter, "Night mode now (cancelled sunrise)")
                ramp.value = null
                runtimeRepository.update { it.copy(nightOverride = override, sunrise = null) }
                return@launch
            }
            val override = if (decide(i).mode == NightMode.NIGHT) {
                nightPolicy.forceDay(now.toInstant(), "Day mode now")
            } else {
                nightPolicy.forceNight(now, i.alarmAfter, "Night mode now")
            }
            runtimeRepository.update { it.copy(nightOverride = override) }
        }
    }

    /**
     * "End Sunrise": stop a sunrise now (in its ramp, hold or fade), hand the backlight straight back to
     * auto-brightness and hold day mode until the room's light says day (see [NightModePolicy]).
     */
    fun endSunrise() {
        closeMenu()
        if (ramp.value == null) return
        ramp.value = null
        val day = nightPolicy.forceDay(clock.instant(), "End Sunrise")
        viewModelScope.launch { runtimeRepository.update { it.copy(sunrise = null, nightOverride = day) } }
    }

    // ---- internals ----

    private suspend fun currentInputs() = Inputs(
        settingsRepository.get(), alarmRepository.getAll(), runtimeRepository.get(), ZonedDateTime.now(clock),
        ramp.value, weatherRepository.forecast.value,
    )

    private fun decide(i: Inputs) = nightPolicy.decide(i.now.toInstant(), i.runtime.nightOverride, i.runtime.lightMode)

    /**
     * Saves the mode the light switched to. Switching to day during a silent sunrise also records when, which
     * ends its full-brightness hold (a sound alarm's sunrise holds until the ringing ends).
     */
    private fun saveLightMode(mode: NightMode) {
        if (savedLightMode == mode) return
        savedLightMode = mode
        val now = clock.instant()
        viewModelScope.launch {
            runtimeRepository.update { cur ->
                val sunrise = cur.sunrise
                val bright = sunrise?.takeIf {
                    mode == NightMode.DAY && it.brightAt == null && it.ringAlarmId == null &&
                        !SunriseRamp(it.startAt, it.rampMinutes).isFinished(now)
                }?.copy(brightAt = now)
                cur.copy(lightMode = mode, sunrise = bright ?: sunrise)
            }
        }
    }

    /** What the clock shows, for the event log: the sunrise ramp counts as its own mode. */
    private enum class Shown { DAY, NIGHT, SUNRISE }

    /** Logs the shown mode once at start and then on every change, with what caused it. */
    private fun logModeChanges() {
        viewModelScope.launch {
            var previous: Shown? = null
            inputs.collect { i ->
                val decision = decide(i)
                val shown = when {
                    rampActive(i) != null -> Shown.SUNRISE
                    decision.mode == NightMode.NIGHT -> Shown.NIGHT
                    else -> Shown.DAY
                }
                if (shown == previous) return@collect
                val cause = when {
                    shown == Shown.SUNRISE -> "sunrise alarm"
                    decision.override != null -> "override: ${decision.override.reason ?: decision.override.mode}"
                    i.runtime.lightMode == null -> "no light reading yet"
                    else -> "light"
                }
                val change = previous?.let { "$it -> $shown" } ?: "start $shown"
                val luxText = lux?.let { String.format(Locale.ROOT, "%.0f", it) } ?: "-"
                eventLog.log("mode", "$change ($cause) lux=$luxText")
                previous = shown
            }
        }
    }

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
        val background = backgroundResolver.resolve(i.now.toLocalDateTime(), s)
        return ClockUiState(
            time = ClockFormat.time(i.now.toLocalTime(), s.use24Hour),
            date = ClockFormat.date(i.now.toLocalDate()),
            holidayName = (background as? BackgroundChoice.ForHoliday)?.holiday?.displayName,
            nextAlarm = next?.takeIf { s.showNextAlarm }?.let { ClockFormat.nextAlarm(it.triggerAt, s.use24Hour) },
            nextAlarmSunrise = next?.alarm?.wake is WakeMethod.Sunrise,
            forecast = i.forecast,
            night = night,
            nightOutline = s.nightOutline,
            darkenOverlay = s.darkenOverlay,
            sunriseOverlayAlpha = ramp?.overlayAlpha(i.now.toInstant()) ?: 0f,
            sunriseActive = ramp != null,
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
