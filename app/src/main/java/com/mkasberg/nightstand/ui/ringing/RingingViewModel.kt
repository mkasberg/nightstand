package com.mkasberg.nightstand.ui.ringing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mkasberg.nightstand.AppContainer
import com.mkasberg.nightstand.data.AlarmRepository
import com.mkasberg.nightstand.data.RuntimeStateRepository
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.format.ClockFormat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.Settings
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.sound.BundledSounds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.Instant
import java.time.LocalTime

/**
 * State for [RingingScreen]: the alarm's label and sound, the current time (ticking each minute, since a
 * snoozed alarm keeps the screen up), and when a snooze ends.
 */
class RingingViewModel(
    alarmId: String,
    alarmRepository: AlarmRepository,
    settingsRepository: SettingsRepository,
    runtimeRepository: RuntimeStateRepository,
    clock: Clock,
) : ViewModel() {
    constructor(c: AppContainer, alarmId: String) :
        this(alarmId, c.alarmRepository, c.settingsRepository, c.runtimeStateRepository, c.clock)

    val state: StateFlow<RingingUiState?> =
        combine(settingsRepository.settings, alarmRepository.alarms, runtimeRepository.state, minuteTicks(clock)) { s, alarms, rt, now ->
            alarms.firstOrNull { it.id == alarmId }?.let { toUi(it, s, rt, now, clock) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        fun toUi(alarm: Alarm, s: Settings, rt: RuntimeState, now: Instant, clock: Clock): RingingUiState {
            val what = (alarm.wake as? WakeMethod.Sound)?.let { BundledSounds.displayName(it.sound) }
            val snoozedUntil = rt.snoozedUntil[alarm.id]?.takeIf { alarm.id in rt.snoozedAlarms }
            return RingingUiState(
                title = listOfNotNull(alarm.label.ifBlank { null }, what).joinToString(" · ").ifBlank { "Alarm" },
                time = ClockFormat.time(LocalTime.ofInstant(now, clock.zone), s.use24Hour),
                snoozeMinutes = s.snoozeMinutes,
                snoozedUntil = snoozedUntil?.let { ClockFormat.timeString(LocalTime.ofInstant(it, clock.zone), s.use24Hour) },
            )
        }

        /** The current instant now and at the start of every minute. */
        private fun minuteTicks(clock: Clock): Flow<Instant> = flow {
            while (true) {
                val now = clock.instant()
                emit(now)
                delay(60_000 - now.toEpochMilli() % 60_000)
            }
        }
    }
}
