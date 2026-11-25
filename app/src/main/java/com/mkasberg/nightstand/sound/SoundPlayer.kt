package com.mkasberg.nightstand.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import androidx.core.net.toUri
import com.mkasberg.nightstand.alarm.SoundFade
import com.mkasberg.nightstand.model.AlarmSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Plays one alarm sound at a time on the alarm stream (`USAGE_ALARM`). A device file that cannot be opened
 * falls back to the default bundled sound so an alarm is never silent. Call from the main thread.
 */
class SoundPlayer(private val context: Context, private val scope: CoroutineScope) {
    private var player: MediaPlayer? = null
    private var job: Job? = null
    private var savedStreamVolume: Int? = null
    private var generation = 0

    /**
     * Starts [sound] at [volume] (0..1), fading in over [fadeInSeconds]. With [maxStream] the alarm stream is
     * raised to its maximum for the duration so [volume] alone decides the loudness. [onStopped] runs when a
     * non-looping sound ends or [maxPlayMillis] elapses.
     */
    fun play(
        sound: AlarmSound,
        volume: Float,
        fadeInSeconds: Int,
        loop: Boolean,
        maxStream: Boolean,
        maxPlayMillis: Long? = null,
        onStopped: () -> Unit = {},
    ) {
        stop()
        val gen = ++generation
        if (maxStream) raiseStream()
        job = scope.launch {
            val mp = withContext(Dispatchers.IO) { openPlayer(sound, loop) }
            if (mp == null || gen != generation) {
                mp?.release()
                if (mp == null && gen == generation) onStopped()
                return@launch
            }
            player = mp
            val startMillis = System.currentTimeMillis()
            mp.setVolume(SoundFade.volumeAt(0, volume, fadeInSeconds), SoundFade.volumeAt(0, volume, fadeInSeconds))
            mp.setOnCompletionListener { if (gen == generation) { stop(); onStopped() } }
            mp.start()
            while (true) {
                val elapsed = System.currentTimeMillis() - startMillis
                val v = SoundFade.volumeAt(elapsed, volume, fadeInSeconds)
                runCatching { mp.setVolume(v, v) }
                if (maxPlayMillis != null && elapsed >= maxPlayMillis) {
                    stop()
                    onStopped()
                    return@launch
                }
                delay(FADE_STEP_MILLIS)
            }
        }
    }

    fun stop() {
        generation++
        job?.cancel()
        job = null
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        savedStreamVolume?.let { saved ->
            runCatching { context.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, saved, 0) }
        }
        savedStreamVolume = null
    }

    private fun raiseStream() {
        val audio = context.getSystemService(AudioManager::class.java)
        savedStreamVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) }
    }

    private fun openPlayer(sound: AlarmSound, loop: Boolean): MediaPlayer? {
        if (sound is AlarmSound.DeviceFile) {
            try {
                return prepared(loop) { it.setDataSource(context, sound.uri.toUri()) }
            } catch (e: Exception) {
                Log.w(TAG, "device sound failed, using the default: $e")
            }
        }
        val bundled = BundledSounds.byId((sound as? AlarmSound.Bundled)?.name ?: "")
        return try {
            prepared(loop) { mp ->
                context.resources.openRawResourceFd(bundled.rawRes).use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "bundled sound failed: $e")
            null
        }
    }

    private fun prepared(loop: Boolean, source: (MediaPlayer) -> Unit): MediaPlayer {
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            source(mp)
            mp.isLooping = loop
            mp.prepare()
            return mp
        } catch (e: Exception) {
            mp.release()
            throw e
        }
    }

    private companion object {
        const val TAG = "SoundPlayer"
        const val FADE_STEP_MILLIS = 250L
    }
}
