package com.mkasberg.nightstand.weather

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.weather.WeatherIcon.*
import org.junit.Test

class WeatherIconMapperTest {
    private fun day(s: String) = WeatherIconMapper.map(s, true)
    private fun night(s: String) = WeatherIconMapper.map(s, false)

    @Test fun skyConditionsDay() {
        val table = mapOf(
            "Sunny" to SUNNY, "Mostly Sunny" to SUNNY, "Clear" to SUNNY, "Partly Sunny" to PARTLY_CLOUDY,
            "Partly Cloudy" to PARTLY_CLOUDY, "Mostly Cloudy" to MOSTLY_CLOUDY, "Cloudy" to CLOUDY, "Overcast" to CLOUDY,
            "Increasing Clouds" to PARTLY_CLOUDY, "Decreasing Clouds" to PARTLY_CLOUDY,
            "Mostly Sunny and Breezy" to SUNNY, "Sunny and Windy" to SUNNY, "Windy" to WINDY, "Breezy" to WINDY,
        )
        table.forEach { (text, icon) -> assertThat(day(text)).isEqualTo(icon) }
    }

    @Test fun clearAtNightIsMoon() {
        assertThat(night("Clear")).isEqualTo(CLEAR_NIGHT)
        assertThat(night("Mostly Clear")).isEqualTo(CLEAR_NIGHT)
        assertThat(night("Partly Cloudy")).isEqualTo(PARTLY_CLOUDY)
        assertThat(night("Mostly Cloudy")).isEqualTo(MOSTLY_CLOUDY)
        assertThat(night("Rain")).isEqualTo(RAIN)
    }

    @Test fun precipitation() {
        val table = mapOf(
            "Light Rain" to RAIN, "Rain" to RAIN, "Heavy Rain" to RAIN, "Drizzle" to RAIN, "Light Drizzle" to RAIN,
            "Chance Rain" to RAIN, "Showers" to SHOWERS, "Chance Showers" to SHOWERS, "Rain Showers" to SHOWERS,
            "Slight Chance Rain Showers" to SHOWERS, "Scattered Showers" to SHOWERS,
            "Thunderstorms" to THUNDERSTORM, "Chance Showers And Thunderstorms" to THUNDERSTORM,
            "Slight Chance T-storms" to THUNDERSTORM, "Severe Thunderstorms" to THUNDERSTORM,
            "Light Snow" to SNOW, "Snow Showers" to SNOW, "Chance Snow Showers" to SNOW, "Heavy Snow" to SNOW,
            "Blizzard" to SNOW, "Snow Likely" to SNOW, "Flurries" to SNOW, "Blowing Snow" to SNOW,
            "Chance Rain And Snow" to SLEET, "Rain And Snow Showers" to SLEET, "Wintry Mix" to SLEET, "Sleet" to SLEET,
            "Freezing Rain" to SLEET, "Light Freezing Drizzle" to SLEET, "Ice Pellets" to SLEET, "Chance Freezing Rain" to SLEET,
            "Rain And Freezing Rain" to SLEET, "Snow And Sleet" to SLEET,
        )
        table.forEach { (text, icon) -> assertThat(day(text)).isEqualTo(icon) }
    }

    @Test fun thenClausesUseFirstClause() {
        assertThat(day("Slight Chance Showers And Thunderstorms then Mostly Sunny")).isEqualTo(THUNDERSTORM)
        assertThat(day("Mostly Sunny then Chance Rain")).isEqualTo(SUNNY)
        assertThat(day("Chance Snow then Mostly Cloudy")).isEqualTo(SNOW)
        assertThat(night("Clear then Slight Chance Rain")).isEqualTo(CLEAR_NIGHT)
        assertThat(day("Chance Rain Showers then Partly Sunny")).isEqualTo(SHOWERS)
    }

    @Test fun visibility() {
        assertThat(day("Patchy Fog")).isEqualTo(FOG)
        assertThat(day("Areas Of Fog then Sunny")).isEqualTo(FOG)
        assertThat(day("Dense Fog")).isEqualTo(FOG)
        assertThat(day("Haze")).isEqualTo(HAZE)
        assertThat(day("Areas Of Smoke")).isEqualTo(HAZE)
        assertThat(day("Patchy Blowing Dust")).isEqualTo(HAZE)
        assertThat(day("Fog and Rain")).isEqualTo(RAIN)
    }

    @Test fun precedenceThunderOverEverything() {
        assertThat(day("Rain And Snow And Thunderstorms")).isEqualTo(THUNDERSTORM)
    }

    @Test fun unknownDefaultsToCloudyAndCaseInsensitive() {
        assertThat(day("Something Strange")).isEqualTo(CLOUDY)
        assertThat(day("")).isEqualTo(CLOUDY)
        assertThat(day("MOSTLY SUNNY")).isEqualTo(SUNNY)
    }
}
