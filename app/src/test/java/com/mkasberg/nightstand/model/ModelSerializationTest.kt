package com.mkasberg.nightstand.model

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.data.NightstandJson
import com.mkasberg.nightstand.night.NightMode
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

class ModelSerializationTest {
    private inline fun <reified T> roundTrip(value: T): T {
        val text = NightstandJson.encodeToString(kotlinx.serialization.serializer<T>(), value)
        return NightstandJson.decodeFromString(kotlinx.serialization.serializer<T>(), text)
    }

    @Test fun repeatingSoundAlarmRoundTrips() {
        val a = Alarm("a", 6, 30, "Work", true, AlarmSchedule.Repeating(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)),
            WakeMethod.Sound(AlarmSound.DeviceFile("content://x/1")))
        assertThat(roundTrip(a)).isEqualTo(a)
    }

    @Test fun oneTimeSunriseAlarmRoundTrips() {
        val a = Alarm("b", 5, 5, "", false, AlarmSchedule.OneTime(LocalDate.of(2026, 12, 25)), WakeMethod.Sunrise(12))
        assertThat(roundTrip(a)).isEqualTo(a)
    }

    @Test fun bundledSoundRoundTrips() {
        val a = Alarm(wake = WakeMethod.Sound(AlarmSound.Bundled("birds")))
        assertThat(roundTrip(a)).isEqualTo(a)
    }

    @Test fun dateIsStoredAsIsoString() {
        val text = NightstandJson.encodeToString(Alarm.serializer(), Alarm(schedule = AlarmSchedule.OneTime(LocalDate.of(2026, 1, 2))))
        assertThat(text).contains("2026-01-02")
    }

    @Test fun defaultsAreSensible() {
        val a = Alarm()
        assertThat(a.enabled).isTrue()
        assertThat(a.schedule).isEqualTo(AlarmSchedule.Repeating(AlarmSchedule.ALL_DAYS))
        assertThat(a.id).isNotEmpty()
        assertThat(Alarm().id).isNotEqualTo(a.id)
    }

    @Test(expected = IllegalArgumentException::class) fun invalidHourRejected() { Alarm(hour = 24) }

    @Test fun settingsDefaultsMatchSpec() {
        val s = Settings()
        assertThat(s.snoozeMinutes).isEqualTo(9)
        assertThat(s.fadeInSeconds).isEqualTo(90)
        assertThat(s.temperatureUnit).isEqualTo(TemperatureUnit.F)
        assertThat(s.rotation).isEqualTo(BackgroundRotation.DAILY)
        assertThat(s.menuAccent).isEqualTo(MenuAccent.AMBER)
        assertThat(s.nightOutline).isEqualTo(NightOutline.DEFAULT)
        assertThat(Settings.RING_TIMEOUT_MINUTES).isEqualTo(5)
    }

    @Test fun colorsMatchSpec() {
        assertThat(NightOutline.BRIGHT.argb).isEqualTo(0xFF7A1A1AL)
        assertThat(NightOutline.DEFAULT.argb).isEqualTo(0xFF5A1010L)
        assertThat(NightOutline.DIM.argb).isEqualTo(0xFF3D0A0AL)
        assertThat(MenuAccent.AMBER.argb).isEqualTo(0xFFF2A65AL)
        assertThat(MenuAccent.BLUE.argb).isEqualTo(0xFF7AA2F7L)
        assertThat(MenuAccent.PURPLE.argb).isEqualTo(0xFFBB9AF7L)
    }

    @Test fun settingsRoundTripWithEverythingSet() {
        val s = Settings(
            use24Hour = true, nightOutline = NightOutline.DIM, menuAccent = MenuAccent.PURPLE,
            weatherLocation = WeatherLocation("Denver", "Colorado", 39.7, -104.9),
            temperatureUnit = TemperatureUnit.C, background = BackgroundSource.DeviceFolder("content://tree/1"),
            rotation = BackgroundRotation.DAILY, darkenOverlay = 0.5f,
        )
        assertThat(roundTrip(s)).isEqualTo(s)
    }

    @Test fun unknownKeysAreIgnoredAndMissingUseDefaults() {
        val s = NightstandJson.decodeFromString(Settings.serializer(), """{"use24Hour":true,"futureField":1}""")
        assertThat(s.use24Hour).isTrue()
        assertThat(s.snoozeMinutes).isEqualTo(9)
    }

    @Test fun settingsSavedWithTheOldNightStartStillLoad() {
        val s = NightstandJson.decodeFromString(Settings.serializer(), """{"use24Hour":true,"fixedNightStartMinute":1350}""")
        assertThat(s.use24Hour).isTrue()
    }

    @Test fun runtimeStateRoundTrips() {
        val rs = RuntimeState(
            skippedOccurrences = mapOf("a" to Instant.parse("2026-11-25T13:30:00Z")),
            snoozedUntil = mapOf("b" to Instant.parse("2026-11-25T14:00:00Z")),
            nightOverride = NightOverride.forceNight(Instant.parse("2026-11-25T01:00:00Z"), Instant.parse("2026-11-25T13:00:00Z")),
            sunrise = SunriseRampState(Instant.parse("2026-11-25T13:20:00Z"), 10, Instant.parse("2026-11-25T13:35:00Z")),
            lightMode = NightMode.NIGHT,
        )
        assertThat(roundTrip(rs)).isEqualTo(rs)
        assertThat(roundTrip(RuntimeState(nightOverride = NightOverride.forceDay(Instant.EPOCH)))).isEqualTo(
            RuntimeState(nightOverride = NightOverride.forceDay(Instant.EPOCH)),
        )
    }

    @Test fun weatherLocationDisplayName() {
        assertThat(WeatherLocation("Denver", "Colorado", 0.0, 0.0).displayName).isEqualTo("Denver, Colorado")
        assertThat(WeatherLocation("Denver", null, 0.0, 0.0).displayName).isEqualTo("Denver")
    }
}
