package com.mkasberg.nightstand.night

import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.NightOverrideMode
import com.mkasberg.nightstand.model.Settings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Day or night. */
enum class NightMode { DAY, NIGHT }

/**
 * Result of [NightModePolicy.decide]. [override] is the override that decided [mode], or null when the
 * schedule did. When [overrideExpired] is true the caller should clear `RuntimeState.nightOverride` (the
 * decision already ignores it).
 */
data class NightDecision(
    val mode: NightMode,
    val overrideExpired: Boolean = false,
    val override: NightOverride? = null,
)

/**
 * Decides DAY vs NIGHT. Pure and time-injected. The light sensor plays no part (see the README).
 *
 * Schedule: night starts every day at [Settings.nightStart] (S) and lasts until the first alarm after S
 * (sound or sunrise, at its fire time). With no alarm it does not end by itself.
 *
 * Overrides (data in `RuntimeState.nightOverride`):
 * - FORCED_DAY ("Day mode now", alarm ringing/ended, dismissal, "Dismiss next") holds DAY until the next
 *   scheduled night start after `setAt`.
 * - FORCED_NIGHT ("Night mode now") holds NIGHT until `until` (the next alarm when it was set), or with no
 *   `until` until another override replaces it.
 */
class NightModePolicy {

    /**
     * @param alarmAfter returns the first alarm fire time strictly after the given time (ignoring
     *   snoozes), or null. Build it from `NextAlarmCalculator.next` with skipped occurrences.
     */
    fun decide(
        now: ZonedDateTime,
        settings: Settings,
        override: NightOverride?,
        alarmAfter: (ZonedDateTime) -> ZonedDateTime?,
    ): NightDecision {
        val base = scheduledMode(now, settings, alarmAfter)
        if (override == null) return NightDecision(base)
        val nowI = now.toInstant()
        val expired = when (override.mode) {
            NightOverrideMode.FORCED_NIGHT -> override.until != null && !nowI.isBefore(override.until)
            NightOverrideMode.FORCED_DAY -> !nowI.isBefore(nextNightStart(override.setAt.atZone(now.zone), settings).toInstant())
        }
        if (expired) return NightDecision(base, overrideExpired = true)
        val forced = if (override.mode == NightOverrideMode.FORCED_NIGHT) NightMode.NIGHT else NightMode.DAY
        return NightDecision(forced, override = override)
    }

    /** Schedule-only decision, ignoring overrides. */
    fun scheduledMode(now: ZonedDateTime, settings: Settings, alarmAfter: (ZonedDateTime) -> ZonedDateTime?): NightMode {
        val start = latestNightStartAtOrBefore(now, settings) ?: return NightMode.DAY
        val end = alarmAfter(start)
        return if (end == null || now.toInstant().isBefore(end.toInstant())) NightMode.NIGHT else NightMode.DAY
    }

    /** Night start on a given local [date]. */
    fun nightStartOn(date: LocalDate, zone: ZoneId, settings: Settings): ZonedDateTime =
        ZonedDateTime.of(date, settings.nightStart, zone)

    /** First night start strictly after [after]. */
    fun nextNightStart(after: ZonedDateTime, settings: Settings): ZonedDateTime =
        (-1L..2L).map { nightStartOn(after.toLocalDate().plusDays(it), after.zone, settings) }
            .filter { it.toInstant().isAfter(after.toInstant()) }
            .minBy { it.toInstant() }

    private fun latestNightStartAtOrBefore(now: ZonedDateTime, settings: Settings): ZonedDateTime? =
        (-2L..1L).map { nightStartOn(now.toLocalDate().plusDays(it), now.zone, settings) }
            .filter { !it.toInstant().isAfter(now.toInstant()) }
            .maxByOrNull { it.toInstant() }

    /** Builds a FORCED_NIGHT override for "Night mode now", ending at the next alarm (if any). */
    fun forceNight(now: ZonedDateTime, alarmAfter: (ZonedDateTime) -> ZonedDateTime?, reason: String): NightOverride =
        NightOverride.forceNight(now.toInstant(), alarmAfter(now)?.toInstant(), reason)

    /** FORCED_DAY override at [now]. */
    fun forceDay(now: Instant, reason: String): NightOverride = NightOverride.forceDay(now, reason)
}
