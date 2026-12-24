package com.mkasberg.nightstand.model

import com.mkasberg.nightstand.night.NightMode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/** Dim-red levels for the night-mode clock; [argb] is the digit color. */
enum class NightOutline(val argb: Long) {
    BRIGHT(0xFF7A1A1AL),
    DEFAULT(0xFF5A1010L),
    DIM(0xFF3D0A0AL),
}

/** Accent color of the menu and settings screens. */
enum class MenuAccent(val argb: Long) {
    AMBER(0xFFF2A65AL),
    BLUE(0xFF7AA2F7L),
    PURPLE(0xFFBB9AF7L),
}

enum class TemperatureUnit { F, C }

enum class BackgroundRotation { NEVER, DAILY, HOURLY }

/** Weather location chosen by geocoder search. */
@Serializable
data class WeatherLocation(
    val name: String,
    val state: String? = null,
    val lat: Double,
    val lon: Double,
) {
    /** "Denver, Colorado" style label. */
    val displayName: String get() = if (state.isNullOrBlank()) name else "$name, $state"
}

/** Where the day-mode background comes from. */
@Serializable
sealed interface BackgroundSource {
    /** One of the bundled pictures (see `BundledBackgrounds`). */
    @Serializable
    @SerialName("bundled")
    data class Bundled(val name: String) : BackgroundSource

    /** A device folder chosen with the system folder picker (tree URI string). */
    @Serializable
    @SerialName("device_folder")
    data class DeviceFolder(val treeUri: String) : BackgroundSource
}

/** User-editable settings. All fields have defaults, so an empty store yields `Settings()`. */
@Serializable
data class Settings(
    // Clock & night
    val use24Hour: Boolean = false,
    val showNextAlarm: Boolean = true,
    val nightOutline: NightOutline = NightOutline.DEFAULT,
    val menuAccent: MenuAccent = MenuAccent.AMBER,
    /** Backlight 0..1 used in day mode when the light sensor is unavailable. */
    val fallbackBrightness: Float = 0.6f,
    // Weather
    val weatherLocation: WeatherLocation? = null,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.F,
    // Backgrounds
    val background: BackgroundSource = BackgroundSource.Bundled("lake-mcdonald-alpenglow"),
    val rotation: BackgroundRotation = BackgroundRotation.DAILY,
    /** Black overlay strength 0..1 over the background. */
    val darkenOverlay: Float = 0f,
    /** Show a painting instead of the usual background on holidays (see `HolidayCalendar`). */
    val holidayImages: Boolean = false,
    // Sounds
    /** One volume for all alarms, 0..1. */
    val alarmVolume: Float = 0.8f,
    val fadeInSeconds: Int = 90,
    val snoozeMinutes: Int = 9,
) {
    companion object {
        /** An alarm that rings this long unanswered stops and counts as dismissed. */
        const val RING_TIMEOUT_MINUTES = 5
    }
}

/** Manual night/day override kinds. */
enum class NightOverrideMode { FORCED_DAY, FORCED_NIGHT }

/**
 * A manual override of the automatic night/day decision, persisted so it survives restarts.
 *
 * - [NightOverrideMode.FORCED_DAY] ("Day mode now", a sound alarm ringing/ended, "End Sunrise"): day until
 *   the room's light says day; from then on the light decides (see `NightModePolicy`).
 * - [NightOverrideMode.FORCED_NIGHT] ("Night mode now"): night until [until] (the next alarm), or with no
 *   alarm until something else replaces it.
 *
 * [reason] says what set it, for the event log.
 */
@Serializable
data class NightOverride(
    val mode: NightOverrideMode,
    @Serializable(with = InstantMillisSerializer::class) val setAt: Instant,
    @Serializable(with = InstantMillisSerializer::class) val until: Instant? = null,
    val reason: String? = null,
) {
    companion object {
        fun forceDay(now: Instant, reason: String? = null) = NightOverride(NightOverrideMode.FORCED_DAY, now, reason = reason)
        fun forceNight(now: Instant, until: Instant?, reason: String? = null) =
            NightOverride(NightOverrideMode.FORCED_NIGHT, now, until, reason)
    }

    /** True for a FORCED_NIGHT that has not reached [until] at [now]. */
    fun holdsNightAt(now: Instant): Boolean =
        mode == NightOverrideMode.FORCED_NIGHT && (until == null || now.isBefore(until))
}

/** State that changes at runtime and must survive process death. */
@Serializable
data class RuntimeState(
    /**
     * Alarm id to its latest passed occurrence (alarm time): one "Dismiss next" cancelled, or one whose sunrise
     * has started. That occurrence and all before it are not scheduled again. (The name predates the second use;
     * it is kept so saved state still loads.)
     */
    val skippedOccurrences: Map<String, @Serializable(with = InstantMillisSerializer::class) Instant> = emptyMap(),
    /** Alarm id to the instant its snooze ends. */
    val snoozedUntil: Map<String, @Serializable(with = InstantMillisSerializer::class) Instant> = emptyMap(),
    /**
     * Alarms whose entry in [snoozedUntil] is a snooze the user chose, as opposed to the ring pending after
     * a sound alarm's sunrise. While one is snoozed the ringing screen stays up so it can be dismissed.
     */
    val snoozedAlarms: Set<String> = emptySet(),
    val nightOverride: NightOverride? = null,
    /** The sunrise that started most recently; lets a restarted process resume a ramp in progress. */
    val sunrise: SunriseRampState? = null,
    /** The mode the room's light last switched to (see `LightSwitch`); null before the first switch. */
    val lightMode: NightMode? = null,
)

/**
 * A sunrise ramp that started at [startAt] and lasts [rampMinutes]; [brightAt] is when the room's light first
 * said day during it, which ends its full-brightness hold (see `SunriseRamp`).
 *
 * [ringAlarmId] is set for the sunrise before a sound alarm: its full-brightness hold ignores the room's light
 * and lasts through snoozes until that alarm is dismissed or times out, or is switched off or skipped (at most
 * `SunriseRamp.MAX_HOLD` after the alarm time, like a silent sunrise).
 */
@Serializable
data class SunriseRampState(
    @Serializable(with = InstantMillisSerializer::class) val startAt: Instant,
    val rampMinutes: Int,
    @Serializable(with = InstantMillisSerializer::class) val brightAt: Instant? = null,
    val ringAlarmId: String? = null,
)
