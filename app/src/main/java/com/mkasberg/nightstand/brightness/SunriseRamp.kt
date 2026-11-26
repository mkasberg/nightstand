package com.mkasberg.nightstand.brightness

import java.time.Duration
import java.time.Instant

/** Lowest backlight the device supports, 1/255. */
const val MIN_BACKLIGHT = 1f / 255f

/**
 * Silent sunrise wake-up. At [startAt] the day screen is covered by a 90% black overlay (10% light)
 * that fades linearly to 0 over [rampMinutes] (clamped to 5..15); the backlight rises from
 * [MIN_BACKLIGHT] to a target (the level auto-brightness would choose) over the same period.
 */
class SunriseRamp(val startAt: Instant, rampMinutes: Int) {
    val rampMinutes: Int = rampMinutes.coerceIn(5, 15)
    private val rampMillis = Duration.ofMinutes(this.rampMinutes.toLong()).toMillis()

    /** When the ramp reaches full brightness: the alarm time. */
    val endAt: Instant get() = startAt.plusMillis(rampMillis)

    /** Progress 0..1 at [now] (0 before the start). */
    fun progress(now: Instant): Float =
        ((now.toEpochMilli() - startAt.toEpochMilli()).toFloat() / rampMillis).coerceIn(0f, 1f)

    /** Black overlay alpha: [START_ALPHA] at start, 0 at the end. */
    fun overlayAlpha(now: Instant): Float = START_ALPHA * (1f - progress(now))

    /**
     * Backlight 0..1: from [MIN_BACKLIGHT] to [target] (clamped into min..1) so the ramp ends exactly at
     * the supplied target. Pass the current auto-brightness estimate each frame (see [handbackTarget]).
     */
    fun backlight(now: Instant, target: Float): Float {
        val t = target.coerceIn(MIN_BACKLIGHT, 1f)
        return MIN_BACKLIGHT + (t - MIN_BACKLIGHT) * progress(now)
    }

    fun isFinished(now: Instant): Boolean = !now.isBefore(endAt)

    companion object {
        const val START_ALPHA = 0.9f

        /**
         * Ramp end target so handing back to system auto-brightness shows no jump: the estimate of
         * auto-brightness (0..1, e.g. derived from lux), or [fallback] (e.g. the fixed brightness
         * setting) when it is unknown (no sensor).
         */
        fun handbackTarget(autoEstimate: Float?, fallback: Float): Float =
            (autoEstimate ?: fallback).coerceIn(MIN_BACKLIGHT, 1f)
    }
}
