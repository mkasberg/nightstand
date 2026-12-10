package com.mkasberg.nightstand.night

import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.NightOverrideMode
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZonedDateTime

/** Day or night. */
@Serializable
enum class NightMode { DAY, NIGHT }

/**
 * Result of [NightModePolicy.decide]. [override] is the override that decided [mode], or null when the
 * light did. When [overrideExpired] is true the caller should clear `RuntimeState.nightOverride` (the
 * decision already ignores it).
 */
data class NightDecision(
    val mode: NightMode,
    val overrideExpired: Boolean = false,
    val override: NightOverride? = null,
)

/**
 * Decides DAY vs NIGHT. Pure and time-injected.
 *
 * Automatic: the room's light, as last switched by [LightSwitch] (`RuntimeState.lightMode`). With no reading
 * yet (no light sensor), DAY.
 *
 * Overrides (data in `RuntimeState.nightOverride`):
 * - FORCED_DAY ("Day mode now", a sound alarm, "End Sunrise") holds DAY until the light says DAY; from then on
 *   the light decides, so the next lights-off switches to night.
 * - FORCED_NIGHT ("Night mode now") holds NIGHT until `until` (the next alarm when it was set), or with no
 *   `until` until another override replaces it. The light is ignored meanwhile.
 */
class NightModePolicy {

    fun decide(now: Instant, override: NightOverride?, lightMode: NightMode?): NightDecision {
        val base = lightMode ?: NightMode.DAY
        if (override == null) return NightDecision(base)
        val expired = when (override.mode) {
            NightOverrideMode.FORCED_NIGHT -> override.until != null && !now.isBefore(override.until)
            NightOverrideMode.FORCED_DAY -> lightMode == NightMode.DAY
        }
        if (expired) return NightDecision(base, overrideExpired = true)
        val forced = if (override.mode == NightOverrideMode.FORCED_NIGHT) NightMode.NIGHT else NightMode.DAY
        return NightDecision(forced, override = override)
    }

    /**
     * Builds a FORCED_NIGHT override for "Night mode now", ending at the next alarm (if any).
     *
     * @param alarmAfter returns the first alarm fire time strictly after the given time (ignoring snoozes),
     *   or null. Build it from `NextAlarmCalculator.next` with skipped occurrences.
     */
    fun forceNight(now: ZonedDateTime, alarmAfter: (ZonedDateTime) -> ZonedDateTime?, reason: String): NightOverride =
        NightOverride.forceNight(now.toInstant(), alarmAfter(now)?.toInstant(), reason)

    /** FORCED_DAY override at [now]. */
    fun forceDay(now: Instant, reason: String): NightOverride = NightOverride.forceDay(now, reason)
}
