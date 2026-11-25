package com.mkasberg.nightstand.alarm

/** Alarm volume fade-in. */
object SoundFade {
    /** Fraction of the target volume at elapsed time 0 so the alarm is audible immediately. */
    const val START_FRACTION = 0.05f

    /**
     * Volume (0..1) [elapsedMillis] after ringing starts: linear from [START_FRACTION] of
     * [targetVolume] to [targetVolume] over [fadeInSeconds]; a non-positive fade jumps to target.
     */
    fun volumeAt(elapsedMillis: Long, targetVolume: Float, fadeInSeconds: Int): Float {
        val target = targetVolume.coerceIn(0f, 1f)
        if (fadeInSeconds <= 0) return target
        val progress = (elapsedMillis / (fadeInSeconds * 1000f)).coerceIn(0f, 1f)
        return target * (START_FRACTION + (1f - START_FRACTION) * progress)
    }
}
