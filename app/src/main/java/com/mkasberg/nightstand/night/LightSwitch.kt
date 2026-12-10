package com.mkasberg.nightstand.night

import java.time.Duration
import java.time.Instant

/**
 * Turns light-sensor readings into day/night switches, with a dead band between the thresholds:
 * - a reading of [DAY_AT_OR_ABOVE] lux or more means DAY at once;
 * - readings of [NIGHT_AT_OR_BELOW] lux or less mean NIGHT once they have lasted [NIGHT_HOLD] (a person walking
 *   past the sensor can dip a lit room to 2–5 lux for a moment);
 * - anything between keeps the current mode (and resets the night hold).
 *
 * Pure and time-injected. The sensor reports on change, so a steady dark room sends no more readings: ask
 * [nightDueAt] when to call [nightDue] again.
 */
class LightSwitch {
    private var darkSince: Instant? = null

    /** Records a reading at [now]. Returns DAY when it switches to day at once; null otherwise. */
    fun onReading(lux: Float, now: Instant): NightMode? {
        when {
            lux >= DAY_AT_OR_ABOVE -> {
                darkSince = null
                return NightMode.DAY
            }
            lux <= NIGHT_AT_OR_BELOW -> if (darkSince == null) darkSince = now
            else -> darkSince = null
        }
        return null
    }

    /** When the current dark spell, if any, has lasted long enough to mean NIGHT. */
    fun nightDueAt(): Instant? = darkSince?.plus(NIGHT_HOLD)

    /** True when the dark spell has lasted [NIGHT_HOLD] at [now]. */
    fun nightDue(now: Instant): Boolean = nightDueAt()?.let { !now.isBefore(it) } == true

    companion object {
        const val DAY_AT_OR_ABOVE = 12f
        const val NIGHT_AT_OR_BELOW = 3f
        val NIGHT_HOLD: Duration = Duration.ofSeconds(10)
    }
}
