package com.mkasberg.nightstand.ui.ringing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mkasberg.nightstand.AppContainer
import com.mkasberg.nightstand.data.AlarmRepository
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.format.ClockFormat
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.sound.BundledSounds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Loads the ringing alarm for [RingingScreen]. */
class RingingViewModel(
    alarmId: String,
    alarmRepository: AlarmRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    constructor(c: AppContainer, alarmId: String) : this(alarmId, c.alarmRepository, c.settingsRepository)

    private val _state = MutableStateFlow<RingingUiState?>(null)
    val state: StateFlow<RingingUiState?> = _state

    init {
        viewModelScope.launch {
            val s = settingsRepository.get()
            val alarm = alarmRepository.getAll().firstOrNull { it.id == alarmId } ?: return@launch
            val what = (alarm.wake as? WakeMethod.Sound)?.let { BundledSounds.displayName(it.sound) }
            _state.value = RingingUiState(
                title = listOfNotNull(alarm.label.ifBlank { null }, what).joinToString(" · ").ifBlank { "Alarm" },
                time = ClockFormat.time(alarm.time, s.use24Hour),
                snoozeMinutes = s.snoozeMinutes,
            )
        }
    }
}
