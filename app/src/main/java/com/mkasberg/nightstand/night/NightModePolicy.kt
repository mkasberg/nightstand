package com.mkasberg.nightstand.night

import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.NightOverrideMode
import com.mkasberg.nightstand.model.Settings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Result of [NightModePolicy.decide]. When [overrideExpired] is true the caller should clear
 * `RuntimeState.nightOverride` (the decision already ignores it).
 */
data class NightDecision(val mode: NightMode, val overrideExpired: Boolean = false)

/**
 * Decides DAY vs NIGHT. Pure and time-injected.
 *
 * Automatic source:
 * - **Sensor mode** (a [DetectorSnapshot] is supplied): the detector's state.
 * - **Schedule mode** (no snapshot): night is `[S, E)` where S is the latest night start at or before
 *   now (sunset + offset if the weather location is known and the sun rises/sets that day, otherwise
 *   the fixed night start, default 21:00) and E is the first alarm after S if it is within 24h of S,
 *   else the next fixed end time (default 07:00).
 *
 * Overrides (data in `RuntimeState.nightOverride`):
 * - FORCED_DAY ("Day mode now", alarm ringing/ended, dismissal, "Dismiss next") holds DAY until night
 *   next *starts* after it was set: sensor mode, the detector transitions into NIGHT after `setAt`
 *   (a detector already in NIGHT must first leave and re-enter it); schedule mode, the next scheduled
 *   night start after `setAt`.
 * - FORCED_NIGHT ("Night mode now") holds NIGHT until `until` (the scheduled night end when it was set)
 *   or, in sensor mode, until the detector transitions into DAY after `setAt`.
 */
class NightModePolicy(private val sun: SunCalculator = SunCalculator) {

    /**
     * @param alarmAfter returns the first alarm trigger strictly after the given time (ignoring
     *   snoozes), or null. Build it from `NextAlarmCalculator.next` with skipped occurrences.
     * @param sensor detector snapshot when the light sensor is available, else null.
     */
    fun decide(
        now: ZonedDateTime,
        settings: Settings,
        override: NightOverride?,
        sensor: DetectorSnapshot?,
        alarmAfter: (ZonedDateTime) -> ZonedDateTime?,
    ): NightDecision {
        val base = sensor?.state ?: scheduledMode(now, settings, alarmAfter)
        if (override == null) return NightDecision(base)
        val nowI = now.toInstant()
        return when (override.mode) {
            NightOverrideMode.FORCED_NIGHT -> {
                val expired = (override.until != null && !nowI.isBefore(override.until)) ||
                    (sensor?.lastDayStartAt?.isAfter(override.setAt) == true)
                if (expired) NightDecision(base, true) else NightDecision(NightMode.NIGHT)
            }
            NightOverrideMode.FORCED_DAY -> {
                val nightStarted = if (sensor != null) {
                    sensor.lastNightStartAt?.isAfter(override.setAt) == true
                } else {
                    val next = nextNightStart(override.setAt.atZone(now.zone), settings)
                    !nowI.isBefore(next.toInstant())
                }
                if (nightStarted) NightDecision(base, true) else NightDecision(NightMode.DAY)
            }
        }
    }

    /** Schedule-only decision, ignoring sensor and overrides. */
    fun scheduledMode(now: ZonedDateTime, settings: Settings, alarmAfter: (ZonedDateTime) -> ZonedDateTime?): NightMode {
        val start = latestNightStartAtOrBefore(now, settings) ?: return NightMode.DAY
        return if (now.toInstant().isBefore(nightEnd(start, settings, alarmAfter).toInstant())) NightMode.NIGHT else NightMode.DAY
    }

    /**
     * End of the night that begins/began at [from]: the first alarm after [from] if within 24h, else
     * the next fixed end time after [from].
     */
    fun nightEnd(from: ZonedDateTime, settings: Settings, alarmAfter: (ZonedDateTime) -> ZonedDateTime?): ZonedDateTime {
        val alarm = alarmAfter(from)
        if (alarm != null && Duration.between(from, alarm) <= Duration.ofHours(24)) return alarm
        var end = ZonedDateTime.of(from.toLocalDate(), settings.fixedNightEnd, from.zone)
        if (!end.toInstant().isAfter(from.toInstant())) end = ZonedDateTime.of(from.toLocalDate().plusDays(1), settings.fixedNightEnd, from.zone)
        return end
    }

    /** Night start on a given local [date] (sunset + offset, or the fixed time). */
    fun nightStartOn(date: LocalDate, zone: ZoneId, settings: Settings): ZonedDateTime {
        val loc = settings.weatherLocation
        if (loc != null) {
            val sunset = sun.sunset(loc.lat, loc.lon, date, zone)
            if (sunset != null) return sunset.plusMinutes(settings.sunsetOffsetMinutes.toLong())
        }
        return ZonedDateTime.of(date, settings.fixedNightStart, zone)
    }

    /** First night start strictly after [after]. */
    fun nextNightStart(after: ZonedDateTime, settings: Settings): ZonedDateTime =
        (-1L..2L).map { nightStartOn(after.toLocalDate().plusDays(it), after.zone, settings) }
            .filter { it.toInstant().isAfter(after.toInstant()) }
            .minBy { it.toInstant() }

    private fun latestNightStartAtOrBefore(now: ZonedDateTime, settings: Settings): ZonedDateTime? =
        (-2L..1L).map { nightStartOn(now.toLocalDate().plusDays(it), now.zone, settings) }
            .filter { !it.toInstant().isAfter(now.toInstant()) }
            .maxByOrNull { it.toInstant() }

    /** Builds a FORCED_NIGHT override for "Night mode now", ending at the current night's scheduled end. */
    fun forceNight(now: ZonedDateTime, settings: Settings, alarmAfter: (ZonedDateTime) -> ZonedDateTime?): NightOverride =
        NightOverride.forceNight(now.toInstant(), nightEnd(now, settings, alarmAfter).toInstant())

    /** FORCED_DAY override at [now]. */
    fun forceDay(now: Instant): NightOverride = NightOverride.forceDay(now)
}
