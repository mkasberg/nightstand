package com.mkasberg.nightstand.ui.alarms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mkasberg.nightstand.AppContainer
import com.mkasberg.nightstand.alarm.AlarmScheduler
import com.mkasberg.nightstand.alarm.AlarmStateMachine
import com.mkasberg.nightstand.data.AlarmRepository
import com.mkasberg.nightstand.data.RuntimeStateRepository
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.model.Alarm
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

class AlarmsViewModel(
    private val alarmRepository: AlarmRepository,
    settingsRepository: SettingsRepository,
    private val runtimeRepository: RuntimeStateRepository,
    private val alarmScheduler: AlarmScheduler,
) : ViewModel() {
    constructor(c: AppContainer) : this(c.alarmRepository, c.settingsRepository, c.runtimeStateRepository, c.alarmScheduler)

    val uiState: StateFlow<AlarmsUiState> = combine(alarmRepository.alarms, settingsRepository.settings) { alarms, s ->
        AlarmsUiState(alarmRows(alarms, s.use24Hour))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AlarmsUiState(emptyList()))

    /** The on/off switch. Switching off forgets the alarm's snooze and skipped occurrence. */
    fun setEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            alarmRepository.setEnabled(id, enabled)
            if (!enabled) runtimeRepository.update { AlarmStateMachine.onDisabled(id, it) }
            alarmScheduler.reschedule()
        }
    }
}

/** Edits one alarm (or a new one when [alarmId] is null). */
class AlarmEditorViewModel(
    private val alarmId: String?,
    private val alarmRepository: AlarmRepository,
    private val settingsRepository: SettingsRepository,
    private val runtimeRepository: RuntimeStateRepository,
    private val alarmScheduler: AlarmScheduler,
    private val clock: Clock,
) : ViewModel() {
    constructor(c: AppContainer, alarmId: String?) :
        this(alarmId, c.alarmRepository, c.settingsRepository, c.runtimeStateRepository, c.alarmScheduler, c.clock)

    private val _state = kotlinx.coroutines.flow.MutableStateFlow<AlarmEditorUiState?>(null)

    /** Null until loaded. */
    val state: StateFlow<AlarmEditorUiState?> = _state

    init {
        viewModelScope.launch {
            val s = settingsRepository.get()
            val existing = alarmId?.let { id -> alarmRepository.getAll().firstOrNull { it.id == id } }
            _state.value = AlarmEditorUiState.from(
                alarm = existing ?: Alarm(),
                isNew = existing == null,
                use24Hour = s.use24Hour,
                today = LocalDate.now(clock),
                fadeInSeconds = s.fadeInSeconds,
                snoozeMinutes = s.snoozeMinutes,
            )
        }
    }

    fun onChange(state: AlarmEditorUiState) {
        _state.value = state
    }

    /** Phase 4: call with the content URI returned by the system audio file picker. */
    fun onDeviceFilePicked(uri: String) {
        _state.value = _state.value?.copy(sound = com.mkasberg.nightstand.model.AlarmSound.DeviceFile(uri))
    }

    /** Stores the alarm; an edited alarm forgets its old skip/snooze since its time may have changed. */
    fun save(onDone: () -> Unit) {
        val alarm = _state.value?.toAlarm() ?: return
        viewModelScope.launch {
            alarmRepository.add(alarm)
            runtimeRepository.update { AlarmStateMachine.onDisabled(alarm.id, it) }
            alarmScheduler.reschedule()
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = _state.value?.id ?: return
        viewModelScope.launch {
            alarmRepository.delete(id)
            runtimeRepository.update { AlarmStateMachine.onDisabled(id, it) }
            alarmScheduler.reschedule()
            onDone()
        }
    }
}
