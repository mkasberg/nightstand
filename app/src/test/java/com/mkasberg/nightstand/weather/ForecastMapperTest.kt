package com.mkasberg.nightstand.weather

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.TemperatureUnit
import kotlinx.serialization.json.Json
import org.junit.Test
import java.time.Instant
import java.time.OffsetDateTime

class ForecastMapperTest {
    /** A 12-hour period starting at [start] (Denver local time, e.g. "2026-11-24T06:00"); [hours] long. */
    private fun p(
        name: String, day: Boolean, t: Int, short: String, detail: String = "$short. High around $t.", unit: String = "F",
        start: String = "2026-11-24T06:00", hours: Long = 12,
    ): NwsPeriod {
        val s = OffsetDateTime.parse("$start:00-07:00")
        return NwsPeriod(
            name = name, startTime = s.toString(), endTime = s.plusHours(hours).toString(), isDaytime = day,
            temperature = t, temperatureUnit = unit, shortForecast = short, detailedForecast = detail,
        )
    }

    /** An instant at Denver local time [local], e.g. "2026-11-24T07:00". */
    private fun at(local: String): Instant = OffsetDateTime.parse("$local:00-07:00").toInstant()
    private val sevenAm = at("2026-11-24T07:00")

    // Tuesday Nov 24 through Thursday night.
    private val morning = listOf(
        p("Today", true, 54, "Sunny", "Sunny, with a high near 54. West wind 5 to 10 mph. Gusts could be higher near the foothills."),
        p("Tonight", false, 28, "Partly Cloudy", start = "2026-11-24T18:00"),
        p("Wednesday", true, 58, "Mostly Sunny", start = "2026-11-25T06:00"),
        p("Wednesday Night", false, 34, "Mostly Clear", start = "2026-11-25T18:00"),
        p("Thursday", true, 64, "Chance Rain", start = "2026-11-26T06:00"),
        p("Thursday Night", false, 40, "Rain", start = "2026-11-26T18:00"),
    )
    /** The list NWS gives between midnight and 6 AM Wednesday: "Overnight" until 6, then Wednesday. */
    private val overnight = listOf(p("Overnight", false, 22, "Clear", start = "2026-11-25T03:00", hours = 3)) + morning.drop(2)

    @Test fun morningCase() {
        val f = ForecastMapper.map(morning, TemperatureUnit.F, sevenAm)!!
        assertThat(f.today.high).isEqualTo(54)
        assertThat(f.today.low).isEqualTo(28)
        assertThat(f.today.icon).isEqualTo(WeatherIcon.SUNNY)
        assertThat(f.tomorrow.high).isEqualTo(58)
        assertThat(f.tomorrow.low).isEqualTo(34)
        assertThat(f.tomorrow.icon).isEqualTo(WeatherIcon.SUNNY)
        assertThat(f.tomorrow.description).isEqualTo("Mostly Sunny")
    }

    @Test fun eveningFirstPeriodIsTonightHasNoHigh() {
        for (time in listOf("2026-11-24T18:00", "2026-11-24T20:00", "2026-11-24T23:59")) {
            val f = ForecastMapper.map(morning.drop(1), TemperatureUnit.F, at(time))!!
            assertThat(f.today.high).isNull()
            assertThat(f.today.low).isEqualTo(28)
            assertThat(f.today.icon).isEqualTo(WeatherIcon.PARTLY_CLOUDY)
            assertThat(f.tomorrow.high).isEqualTo(58)
            assertThat(f.tomorrow.low).isEqualTo(34)
        }
    }

    @Test fun eveningClearNightIconIsMoon() {
        val list = listOf(p("Tonight", false, 26, "Mostly Clear", start = "2026-11-24T18:00")) + morning.drop(2)
        val f = ForecastMapper.map(list, TemperatureUnit.F, at("2026-11-24T21:00"))!!
        assertThat(f.today.icon).isEqualTo(WeatherIcon.CLEAR_NIGHT)
    }

    @Test fun afterMidnightTodayIsTheComingDay() {
        val f = ForecastMapper.map(overnight, TemperatureUnit.F, at("2026-11-25T03:00"))!!
        assertThat(f.today.high).isEqualTo(58)
        assertThat(f.today.low).isEqualTo(34) // Wednesday night, not the ending overnight's 22
        assertThat(f.today.icon).isEqualTo(WeatherIcon.SUNNY)
        assertThat(f.today.shortForecast).isEqualTo("Mostly Sunny")
        assertThat(f.tomorrow.high).isEqualTo(64)
        assertThat(f.tomorrow.low).isEqualTo(40)
    }

    @Test fun afterMidnightWithYesterdaysTonightStillFirst() {
        // NWS has not rebuilt the list since the evening: "Tonight" started yesterday and runs until 6 AM.
        val f = ForecastMapper.map(morning.drop(1), TemperatureUnit.F, at("2026-11-25T00:30"))!!
        assertThat(f.today.high).isEqualTo(58)
        assertThat(f.today.low).isEqualTo(34)
        assertThat(f.tomorrow.high).isEqualTo(64)
    }

    @Test fun staleOvernightAfterSixAmIsDropped() {
        // A cached response from before 6 AM, still leading with the ended "Overnight".
        val f = ForecastMapper.map(overnight, TemperatureUnit.F, at("2026-11-25T06:15"))!!
        assertThat(f.today.high).isEqualTo(58)
        assertThat(f.today.low).isEqualTo(34)
        assertThat(f.tomorrow.high).isEqualTo(64)
    }

    @Test fun staleDaytimeAfterSixPmIsDropped() {
        // A cached response from before 6 PM, still leading with the ended daytime period.
        val f = ForecastMapper.map(morning, TemperatureUnit.F, at("2026-11-24T18:20"))!!
        assertThat(f.today.high).isNull()
        assertThat(f.today.low).isEqualTo(28)
        assertThat(f.today.icon).isEqualTo(WeatherIcon.PARTLY_CLOUDY)
        assertThat(f.tomorrow.high).isEqualTo(58)
        assertThat(f.tomorrow.low).isEqualTo(34)
    }

    @Test fun afternoonDaytimeWithoutHighNotSpecialCased() {
        val list = listOf(p("This Afternoon", true, 50, "Cloudy", start = "2026-11-24T13:00", hours = 5)) + morning.drop(1)
        val f = ForecastMapper.map(list, TemperatureUnit.F, at("2026-11-24T13:30"))!!
        assertThat(f.today.high).isEqualTo(50)
        assertThat(f.today.low).isEqualTo(28)
    }

    @Test fun periodsWithoutTimesFallBackToOrder() {
        val untimed = morning.map { it.copy(startTime = "", endTime = "") }
        val f = ForecastMapper.map(untimed, TemperatureUnit.F, sevenAm)!!
        assertThat(f.today.high).isEqualTo(54)
        assertThat(f.tomorrow.high).isEqualTo(58)
        val g = ForecastMapper.map(untimed.drop(1), TemperatureUnit.F, sevenAm)!!
        assertThat(g.today.high).isNull()
        assertThat(g.today.low).isEqualTo(28)
    }

    @Test fun allPeriodsEndedIsNull() {
        assertThat(ForecastMapper.map(morning, TemperatureUnit.F, at("2026-11-27T07:00"))).isNull()
    }

    @Test fun celsiusConversion() {
        val f = ForecastMapper.map(morning, TemperatureUnit.C, sevenAm)!!
        assertThat(f.today.high).isEqualTo(12) // 54F = 12.2C
        assertThat(f.today.low).isEqualTo(-2)  // 28F = -2.2C
        assertThat(f.tomorrow.high).isEqualTo(14) // 58F = 14.4
        assertThat(f.unit).isEqualTo(TemperatureUnit.C)
    }

    @Test fun nwsReportingCelsiusToFahrenheit() {
        assertThat(ForecastMapper.temp(p("x", true, 20, "Sunny", unit = "C"), TemperatureUnit.F)).isEqualTo(68)
        assertThat(ForecastMapper.temp(p("x", true, 20, "Sunny", unit = "C"), TemperatureUnit.C)).isEqualTo(20)
        assertThat(ForecastMapper.temp(p("x", true, 32, "Sunny"), TemperatureUnit.C)).isEqualTo(0)
        assertThat(ForecastMapper.temp(p("x", true, -4, "Sunny"), TemperatureUnit.C)).isEqualTo(-20)
    }

    @Test fun notEnoughPeriodsIsNull() {
        assertThat(ForecastMapper.map(emptyList(), TemperatureUnit.F, sevenAm)).isNull()
        assertThat(ForecastMapper.map(morning.take(2), TemperatureUnit.F, sevenAm)).isNull()
    }

    @Test fun missingTrailingNightGivesNullLow() {
        val f = ForecastMapper.map(morning.take(3), TemperatureUnit.F, sevenAm)!!
        assertThat(f.tomorrow.low).isNull()
    }

    @Test fun todayDescriptionKeepsWholeSentencesWithin90() {
        val f = ForecastMapper.map(morning, TemperatureUnit.F, sevenAm)!!
        assertThat(f.today.description).isEqualTo("Sunny, with a high near 54. West wind 5 to 10 mph.")
        assertThat(f.today.description.length).isAtMost(90)
    }

    @Test fun descriptionTrimming() {
        assertThat(ForecastMapper.trimDescription("One. Two. Three.", 90)).isEqualTo("One. Two.")
        assertThat(ForecastMapper.trimDescription("Short.", 90)).isEqualTo("Short.")
        assertThat(ForecastMapper.trimDescription("", 90)).isEqualTo("")
        val long = "A very long first sentence that keeps going and going and going well beyond the available room for it to fit."
        val t = ForecastMapper.trimDescription(long, 50)
        assertThat(t.length).isAtMost(50)
        assertThat(t).endsWith("…")
        assertThat(ForecastMapper.trimDescription("First sentence here. " + "x".repeat(100) + ".", 40)).isEqualTo("First sentence here.")
        assertThat(ForecastMapper.trimDescription("No period at all", 90)).isEqualTo("No period at all")
        assertThat(ForecastMapper.trimDescription("Sunny.  High   near 54.", 90)).isEqualTo("Sunny. High near 54.")
    }

    @Test fun tomorrowDescriptionIsOneShortLine() {
        val long = morning.toMutableList().also { it[2] = p("Wednesday", true, 58, "Slight Chance Showers And Thunderstorms then Mostly Sunny and Breezy and Cool", start = "2026-11-25T06:00") }
        val f = ForecastMapper.map(long, TemperatureUnit.F, sevenAm)!!
        assertThat(f.tomorrow.description.length).isAtMost(ForecastMapper.TOMORROW_DESCRIPTION_MAX)
        assertThat(f.tomorrow.description).doesNotContain("\n")
        assertThat(f.tomorrow.icon).isEqualTo(WeatherIcon.THUNDERSTORM)
    }

    @Test fun realNwsFixtureMapsEveningCase() {
        val text = javaClass.classLoader!!.getResource("nws_forecast_denver.json")!!.readText()
        val periods = Json { ignoreUnknownKeys = true }.decodeFromString(ForecastFixture.serializer(), text).properties.periods
        val f = ForecastMapper.map(periods, TemperatureUnit.F, at("2026-11-24T20:00"))!!
        assertThat(f.today.high).isNull()
        assertThat(f.today.low).isEqualTo(26)
        assertThat(f.tomorrow.high).isEqualTo(54)
        assertThat(f.tomorrow.low).isEqualTo(28)
        // The same fetch at 2 AM: today is Wednesday.
        val g = ForecastMapper.map(periods, TemperatureUnit.F, at("2026-11-25T02:00"))!!
        assertThat(g.today.high).isEqualTo(54)
        assertThat(g.today.low).isEqualTo(28)
        assertThat(g.tomorrow.high).isEqualTo(58)
    }

    @kotlinx.serialization.Serializable private data class ForecastFixture(val properties: Props)
    @kotlinx.serialization.Serializable private data class Props(val periods: List<NwsPeriod>)

    @Test fun currentTemperatureConvertedToUnit() {
        val f = ForecastMapper.map(morning, TemperatureUnit.F, sevenAm, Temperature(8.3, TemperatureUnit.C))!!
        assertThat(f.current).isEqualTo(47)
        assertThat(ForecastMapper.map(morning, TemperatureUnit.F, sevenAm)!!.current).isNull()
    }

    @Test fun observationOlderThan90MinutesIsNotCurrent() {
        val at = java.time.Instant.parse("2026-11-24T19:00:00Z")
        val obs = Observation("KBKF", at, Temperature(5.0, TemperatureUnit.C))
        assertThat(ForecastMapper.observedTemperature(obs, at.plus(java.time.Duration.ofMinutes(90)))).isEqualTo(obs.temperature)
        assertThat(ForecastMapper.observedTemperature(obs, at.plus(java.time.Duration.ofMinutes(91)))).isNull()
        assertThat(ForecastMapper.observedTemperature(obs.copy(temperature = null), at)).isNull()
    }

    @Test fun hourlyTemperaturePicksThePeriodContainingNow() {
        fun h(start: String, end: String, t: Int) = NwsPeriod(startTime = start, endTime = end, isDaytime = true, temperature = t)
        val hourly = listOf(
            h("2026-11-24T12:00:00-07:00", "2026-11-24T13:00:00-07:00", 45),
            h("2026-11-24T13:00:00-07:00", "2026-11-24T14:00:00-07:00", 49),
        )
        assertThat(ForecastMapper.hourlyTemperature(hourly, java.time.Instant.parse("2026-11-24T20:30:00Z")))
            .isEqualTo(Temperature(49.0, TemperatureUnit.F))
        // Nothing contains now (the list is old or new): the first period.
        assertThat(ForecastMapper.hourlyTemperature(hourly, java.time.Instant.parse("2026-11-25T08:00:00Z"))!!.value).isEqualTo(45.0)
        assertThat(ForecastMapper.hourlyTemperature(emptyList(), java.time.Instant.EPOCH)).isNull()
    }
}
