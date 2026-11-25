package com.mkasberg.nightstand.night

import java.time.Duration
import java.time.Instant

/** Day or night. */
enum class NightMode { DAY, NIGHT }

/** Immutable view of a [LuxNightDetector] used by `NightModePolicy`. */
data class DetectorSnapshot(
    val state: NightMode,
    /** When the detector last switched into NIGHT, or null if it has not since creation. */
    val lastNightStartAt: Instant?,
    /** When the detector last switched into DAY. */
    val lastDayStartAt: Instant?,
)

/**
 * Hysteresis with hold time for the ambient light sensor. Not thread-safe; confine to one thread.
 *
 * - DAY becomes NIGHT only after lux stayed `< nightLux` continuously for [holdSeconds].
 * - NIGHT becomes DAY only after lux stayed `> dayLux` continuously for [holdSeconds].
 * - A reading that does not satisfy the pending condition (including readings inside the dead band
 *   `nightLux..dayLux`) cancels the pending transition; the hold timer restarts at the next satisfying
 *   reading.
 * - The sensor is on-change: a satisfying reading is considered to persist until a new reading arrives,
 *   so call [evaluate] periodically (e.g. each second) to complete a transition with no new readings.
 * - Before the first reading nothing is pending and the state stays at [initial].
 */
class LuxNightDetector(
    var nightLux: Float = 30f,
    var dayLux: Float = 80f,
    var holdSeconds: Int = 30,
    initial: NightMode = NightMode.DAY,
) {
    var state: NightMode = initial
        private set
    var lastNightStartAt: Instant? = null
        private set
    var lastDayStartAt: Instant? = null
        private set
    /** Most recent lux reading, or null. */
    var lastLux: Float? = null
        private set
    private var pendingSince: Instant? = null

    fun snapshot() = DetectorSnapshot(state, lastNightStartAt, lastDayStartAt)

    /** Feeds a sensor reading taken at [at] and evaluates the transition at that time. */
    fun onReading(at: Instant, lux: Float): NightMode {
        lastLux = lux
        val satisfies = satisfiesPending(lux)
        if (!satisfies) pendingSince = null else if (pendingSince == null) pendingSince = at
        return evaluate(at)
    }

    /** Completes a pending transition if the hold time has elapsed by [now]. */
    fun evaluate(now: Instant): NightMode {
        val since = pendingSince
        if (since != null && lastLux != null && !now.isBefore(since.plus(Duration.ofSeconds(holdSeconds.toLong())))) {
            if (state == NightMode.DAY) {
                state = NightMode.NIGHT
                lastNightStartAt = now
            } else {
                state = NightMode.DAY
                lastDayStartAt = now
            }
            pendingSince = null
            // Starting a new hold for the opposite direction can't be satisfied by the same reading.
        }
        return state
    }

    private fun satisfiesPending(lux: Float) = when (state) {
        NightMode.DAY -> lux < nightLux
        NightMode.NIGHT -> lux > dayLux
    }
}
