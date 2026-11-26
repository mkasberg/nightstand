package com.mkasberg.nightstand.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalTime

/** Dim-red outline levels for night mode; [argb] is the outline color. */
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

enum class BackgroundRotation { NEVER, DAILY }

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
    /** Switch to night when lux stays below this for [nightHoldSeconds]. */
    val nightLux: Float = 30f,
    /** Switch back to day when lux stays above this for [nightHoldSeconds]. */
    val dayLux: Float = 80f,
    val nightHoldSeconds: Int = 30,
    /** Schedule mode: night starts at sunset plus this many minutes (may be negative). */
    val sunsetOffsetMinutes: Int = 0,
    /** Schedule mode without a weather location: night starts at this minute of the day (default 21:00). */
    val fixedNightStartMinute: Int = 21 * 60,
    /** Night ends at this minute of the day when no alarm falls within the next ~24h (default 07:00). */
    val fixedNightEndMinute: Int = 7 * 60,
    /** Backlight 0..1 used in day mode when the light sensor is unavailable. */
    val fallbackBrightness: Float = 0.6f,
    // Weather
    val weatherLocation: WeatherLocation? = null,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.F,
    // Backgrounds
    val background: BackgroundSource = BackgroundSource.Bundled("lake-mcdonald-alpenglow"),
    val rotation: BackgroundRotation = BackgroundRotation.DAILY,
    /** Black overlay strength 0..1 over the background. */
    val darkenOverlay: Float = 0.3f,
    // Sounds
    /** One volume for all alarms, 0..1. */
    val alarmVolume: Float = 0.8f,
    val fadeInSeconds: Int = 90,
    val snoozeMinutes: Int = 9,
) {
    val fixedNightStart: LocalTime get() = LocalTime.of(fixedNightStartMinute / 60, fixedNightStartMinute % 60)
    val fixedNightEnd: LocalTime get() = LocalTime.of(fixedNightEndMinute / 60, fixedNightEndMinute % 60)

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
 * - [NightOverrideMode.FORCED_DAY] ("Day mode now", alarm ringing/ended/dismissed, "Dismiss next"): day
 *   until night mode next starts after [setAt].
 * - [NightOverrideMode.FORCED_NIGHT] ("Night mode now"): night until [until] (the next night end) or,
 *   with the light sensor, until the detector next switches to day after [setAt].
 */
@Serializable
data class NightOverride(
    val mode: NightOverrideMode,
    @Serializable(with = InstantMillisSerializer::class) val setAt: Instant,
    @Serializable(with = InstantMillisSerializer::class) val until: Instant? = null,
) {
    companion object {
        fun forceDay(now: Instant) = NightOverride(NightOverrideMode.FORCED_DAY, now)
        fun forceNight(now: Instant, until: Instant?) = NightOverride(NightOverrideMode.FORCED_NIGHT, now, until)
    }

    /** True for a FORCED_NIGHT that has not reached [until] at [now] (sensor expiry is not considered). */
    fun holdsNightAt(now: Instant): Boolean =
        mode == NightOverrideMode.FORCED_NIGHT && (until == null || now.isBefore(until))
}

/** State that changes at runtime and must survive process death. */
@Serializable
data class RuntimeState(
    /** Alarm id to the occurrence instant that "Dismiss next" cancelled. */
    val skippedOccurrences: Map<String, @Serializable(with = InstantMillisSerializer::class) Instant> = emptyMap(),
    /** Alarm id to the instant its snooze ends. */
    val snoozedUntil: Map<String, @Serializable(with = InstantMillisSerializer::class) Instant> = emptyMap(),
    val nightOverride: NightOverride? = null,
    /** The silent sunrise that started most recently; lets a restarted process resume a ramp in progress. */
    val sunrise: SunriseRampState? = null,
)

/** A sunrise ramp that started at [startAt] and lasts [rampMinutes] (see `SunriseRamp`). */
@Serializable
data class SunriseRampState(
    @Serializable(with = InstantMillisSerializer::class) val startAt: Instant,
    val rampMinutes: Int,
)
