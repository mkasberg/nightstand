package com.mkasberg.nightstand.alarm

import kotlin.math.pow

/** Alarm volume fade-in. */
object SoundFade {
    /**
     * Gain (relative to the target volume) at elapsed time 0: 0.01 = 40 dB below the target, so the
     * alarm starts very quiet but audible.
     */
    const val START_FRACTION = 0.01f

    /**
     * Volume (0..1) [elapsedMillis] after ringing starts. It rises from [START_FRACTION] of
     * [targetVolume] to [targetVolume] over [fadeInSeconds], evenly in decibels (exponential in
     * amplitude), so loudness grows steadily instead of jumping up in the first few seconds as a
     * linear amplitude ramp would. A non-positive fade jumps straight to the target.
     */
    fun volumeAt(elapsedMillis: Long, targetVolume: Float, fadeInSeconds: Int): Float {
        val target = targetVolume.coerceIn(0f, 1f)
        if (fadeInSeconds <= 0) return target
        val progress = (elapsedMillis / (fadeInSeconds * 1000f)).coerceIn(0f, 1f)
        return target * START_FRACTION.pow(1f - progress)
    }
}
