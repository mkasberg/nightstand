package com.mkasberg.nightstand.sound

import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.model.AlarmSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Plays a bundled sound for about 5 seconds at the alarm volume, for the Sounds settings. */
class SoundPreview(
    private val player: SoundPlayer,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val _playing = MutableStateFlow<String?>(null)

    /** Id of the sound being previewed, or null. */
    val playing: StateFlow<String?> = _playing

    /** Starts [soundId]; stops instead when it is already playing. A new sound replaces the previous one. */
    fun toggle(soundId: String) {
        if (_playing.value == soundId) {
            stop()
            return
        }
        _playing.value = soundId
        scope.launch {
            val volume = settings.get().alarmVolume
            // The state may have changed while reading the settings.
            if (_playing.value != soundId) return@launch
            player.play(
                AlarmSound.Bundled(soundId), volume, fadeInSeconds = 0, loop = true, maxStream = false,
                maxPlayMillis = PREVIEW_MILLIS,
                onStopped = { if (_playing.value == soundId) _playing.value = null },
            )
        }
    }

    fun stop() {
        player.stop()
        _playing.value = null
    }

    companion object {
        const val PREVIEW_MILLIS = 5_000L
    }
}
