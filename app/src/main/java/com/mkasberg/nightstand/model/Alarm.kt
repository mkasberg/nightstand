package com.mkasberg.nightstand.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** Name of the bundled alarm sound used by default. */
const val DEFAULT_BUNDLED_SOUND = "default"

/**
 * A user alarm.
 *
 * @property id stable unique id (UUID string); runtime state is keyed by it.
 * @property hour local hour 0..23.
 * @property minute local minute 0..59.
 * @property label optional user label.
 * @property enabled the on/off switch. A one-time alarm turns itself off after it fires.
 * @property schedule when the alarm repeats / fires.
 * @property wake how the alarm wakes the user.
 */
@Serializable
data class Alarm(
    val id: String = UUID.randomUUID().toString(),
    val hour: Int = 7,
    val minute: Int = 0,
    val label: String = "",
    val enabled: Boolean = true,
    val schedule: AlarmSchedule = AlarmSchedule.Repeating(),
    val wake: WakeMethod = WakeMethod.Sound(AlarmSound.Bundled(DEFAULT_BUNDLED_SOUND)),
) {
    init {
        require(hour in 0..23) { "hour out of range: $hour" }
        require(minute in 0..59) { "minute out of range: $minute" }
    }

    /** Local time of day at which the alarm fires. */
    val time: LocalTime get() = LocalTime.of(hour, minute)

    companion object {
        /**
         * The alarm a fresh install starts with: a silent sunrise at 8:00 AM every day. It has a fixed id so
         * runtime state (skips, snoozes) still matches it before it is first saved.
         */
        val FIRST_INSTALL_SUNRISE = Alarm(
            id = "first-install-sunrise",
            hour = 8,
            minute = 0,
            schedule = AlarmSchedule.Repeating(),
            wake = WakeMethod.Sunrise(),
        )
    }
}

/** When an [Alarm] fires. */
@Serializable
sealed interface AlarmSchedule {
    /**
     * Fires on each of [days]. An empty set never fires (treated as "no schedule").
     */
    @Serializable
    @SerialName("repeating")
    data class Repeating(val days: Set<DayOfWeek> = ALL_DAYS) : AlarmSchedule

    /** Fires once on [date], then switches itself off. */
    @Serializable
    @SerialName("one_time")
    data class OneTime(@Serializable(with = LocalDateSerializer::class) val date: LocalDate) : AlarmSchedule

    companion object {
        val ALL_DAYS: Set<DayOfWeek> = DayOfWeek.entries.toSet()
        val WEEKDAYS: Set<DayOfWeek> = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )
    }
}

/** How an [Alarm] wakes the user. */
@Serializable
sealed interface WakeMethod {
    /**
     * Rings [sound] with a volume fade-in. A sunrise of [sunriseMinutes] (5..15; values outside are clamped)
     * runs before it, so the screen is at full brightness when the alarm rings.
     */
    @Serializable
    @SerialName("sound")
    data class Sound(val sound: AlarmSound, val sunriseMinutes: Int = Sunrise.DEFAULT_RAMP_MINUTES) : WakeMethod {
        /** [sunriseMinutes] clamped to [Sunrise.MIN_RAMP_MINUTES]..[Sunrise.MAX_RAMP_MINUTES]. */
        val clampedSunriseMinutes: Int get() = sunriseMinutes.coerceIn(Sunrise.MIN_RAMP_MINUTES, Sunrise.MAX_RAMP_MINUTES)
    }

    /**
     * Silent sunrise: the day screen starts at 10% light and brightens linearly over [rampMinutes]
     * (5..15; values outside are clamped), starting that long before the alarm time so it is fully
     * bright at the alarm time.
     */
    @Serializable
    @SerialName("sunrise")
    data class Sunrise(val rampMinutes: Int = DEFAULT_RAMP_MINUTES) : WakeMethod {
        /** [rampMinutes] clamped to [MIN_RAMP_MINUTES]..[MAX_RAMP_MINUTES]. */
        val clampedRampMinutes: Int get() = rampMinutes.coerceIn(MIN_RAMP_MINUTES, MAX_RAMP_MINUTES)

        companion object {
            const val DEFAULT_RAMP_MINUTES = 10
            const val MIN_RAMP_MINUTES = 5
            const val MAX_RAMP_MINUTES = 15
        }
    }
}

/** An audio source for a sound alarm. */
@Serializable
sealed interface AlarmSound {
    /** A sound shipped in the app, identified by [name]. */
    @Serializable
    @SerialName("bundled")
    data class Bundled(val name: String) : AlarmSound

    /** Any audio file picked on the device, identified by its content [uri]. */
    @Serializable
    @SerialName("device_file")
    data class DeviceFile(val uri: String) : AlarmSound
}
