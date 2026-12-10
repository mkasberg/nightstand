package com.mkasberg.nightstand.brightness

import java.time.Duration
import java.time.Instant

/**
 * Lowest window `screenBrightness` the system accepts: Android 11 maps brightness setting 1..255 to
 * (n - 1) / 254, and the lowest valid value is 1/254 (raw backlight 2). A window value below it (e.g. 1/255)
 * is ignored, and the screen falls back to the system brightness setting.
 */
const val MIN_BACKLIGHT = 1f / 254f

/**
 * Silent sunrise wake-up, in three phases:
 * 1. Ramp: at [startAt] the day screen is covered by a 90% black overlay (10% light) that fades linearly to 0
 *    over [rampMinutes] (clamped to 5..15), while the backlight rises from [MIN_BACKLIGHT] to full (1.0),
 *    overriding auto-brightness, which would keep a dark room's screen dim. It ends at the alarm time ([endAt]).
 * 2. Hold: full backlight from the alarm time until the room's light says day ([brightAt], set by the caller
 *    when the light switches to day; a switch during the ramp ends the hold at the alarm time), or at most
 *    [MAX_HOLD].
 * 3. Fade: over [FADE] the backlight falls linearly to the level auto-brightness would choose, so handing
 *    back to auto-brightness at [finishAt] shows no jump.
 */
class SunriseRamp(val startAt: Instant, rampMinutes: Int, val brightAt: Instant? = null) {
    val rampMinutes: Int = rampMinutes.coerceIn(5, 15)
    private val rampMillis = Duration.ofMinutes(this.rampMinutes.toLong()).toMillis()

    /** When the ramp reaches full brightness: the alarm time. */
    val endAt: Instant get() = startAt.plusMillis(rampMillis)

    /** When the full-brightness hold ends and the fade back to auto-brightness starts. */
    val holdEndAt: Instant
        get() {
            val max = endAt.plus(MAX_HOLD)
            val bright = brightAt ?: return max
            return if (bright.isBefore(endAt)) endAt else minOf(bright, max)
        }

    /** When the whole sunrise is over and auto-brightness takes back over. */
    val finishAt: Instant get() = holdEndAt.plus(FADE)

    /** Ramp progress 0..1 at [now] (0 before the start, 1 from the alarm time on). */
    fun progress(now: Instant): Float = fraction(now, startAt, rampMillis)

    /** Black overlay alpha: [START_ALPHA] at start, 0 from the alarm time on. */
    fun overlayAlpha(now: Instant): Float = START_ALPHA * (1f - progress(now))

    /**
     * Backlight 0..1: rises from [MIN_BACKLIGHT] to 1 during the ramp, holds 1, then falls to [handback]
     * (clamped into min..1) during the fade. Pass the current auto-brightness estimate each frame (see
     * [handbackTarget]) so the fade ends where auto-brightness will be.
     */
    fun backlight(now: Instant, handback: Float): Float {
        if (now.isBefore(endAt)) return MIN_BACKLIGHT + (1f - MIN_BACKLIGHT) * progress(now)
        if (now.isBefore(holdEndAt)) return 1f
        val t = handback.coerceIn(MIN_BACKLIGHT, 1f)
        return 1f + (t - 1f) * fraction(now, holdEndAt, FADE.toMillis())
    }

    /** True once the ramp, hold and fade are all over. */
    fun isFinished(now: Instant): Boolean = !now.isBefore(finishAt)

    private fun fraction(now: Instant, from: Instant, millis: Long): Float =
        ((now.toEpochMilli() - from.toEpochMilli()).toFloat() / millis).coerceIn(0f, 1f)

    companion object {
        const val START_ALPHA = 0.9f

        /** Longest full-brightness hold after the alarm time, if the room stays dark. */
        val MAX_HOLD: Duration = Duration.ofMinutes(60)

        /** Fade from full brightness back to auto-brightness after the hold. */
        val FADE: Duration = Duration.ofMinutes(1)

        /**
         * Fade end target so handing back to system auto-brightness shows no jump: the estimate of
         * auto-brightness (0..1, e.g. derived from lux), or [fallback] (e.g. the fixed brightness
         * setting) when it is unknown (no sensor).
         */
        fun handbackTarget(autoEstimate: Float?, fallback: Float): Float =
            (autoEstimate ?: fallback).coerceIn(MIN_BACKLIGHT, 1f)
    }
}
