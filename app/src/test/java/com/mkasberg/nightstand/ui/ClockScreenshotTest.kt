package com.mkasberg.nightstand.ui

import com.mkasberg.nightstand.model.NightOutline
import com.mkasberg.nightstand.testing.Fixtures
import com.mkasberg.nightstand.testing.echoShow5Paparazzi
import com.mkasberg.nightstand.ui.clock.ClockScreen
import com.mkasberg.nightstand.ui.clock.ClockUiState
import com.mkasberg.nightstand.ui.theme.NightstandTheme
import org.junit.Rule
import org.junit.Test

class ClockScreenshotTest {
    @get:Rule
    val paparazzi = echoShow5Paparazzi()

    private val date = "Tuesday, November 24"

    private fun show(state: ClockUiState, bg: String = "lake-mcdonald-alpenglow") {
        val painter = Fixtures.background(bg)
        paparazzi.snapshot { NightstandTheme { ClockScreen(state, painter, onTap = {}) } }
    }

    @Test
    fun day12HourWithWeatherAndAlarm() = show(
        ClockUiState(Fixtures.time12(7, 15), date, nextAlarm = "Wed 6:30 AM", forecast = Fixtures.forecast),
    )

    @Test
    fun dayNextAlarmSunrise() = show(
        ClockUiState(
            Fixtures.time12(7, 15), date, nextAlarm = "Wed 6:30 AM", nextAlarmSunrise = true, forecast = Fixtures.forecast,
        ),
    )

    /** One-line forecasts: the clock must sit exactly where it does in [day12HourWithWeatherAndAlarm]. */
    @Test
    fun dayShortWeatherDescription() = show(
        ClockUiState(Fixtures.time12(7, 15), date, nextAlarm = "Wed 6:30 AM", forecast = Fixtures.shortForecast),
    )

    @Test
    fun day24HourNoWeather() = show(
        ClockUiState(Fixtures.time24(19, 5), date, nextAlarm = null, forecast = null), bg = "magic-island-sunset",
    )

    @Test
    fun dayLongWeatherDescription() = show(
        ClockUiState(Fixtures.time12(12, 38), date, nextAlarm = "Wed 06:30 AM", forecast = Fixtures.longForecast),
        bg = "moraine-lake-sunrise",
    )

    @Test
    fun night12HourDefaultOutline() = show(ClockUiState(Fixtures.time12(2, 38), date, night = true))

    @Test
    fun nightOutlineBright() = show(ClockUiState(Fixtures.time12(2, 38), date, night = true, nightOutline = NightOutline.BRIGHT))

    @Test
    fun nightOutlineDim() = show(ClockUiState(Fixtures.time12(2, 38), date, night = true, nightOutline = NightOutline.DIM))

    @Test
    fun nightNextAlarm() = show(ClockUiState(Fixtures.time12(2, 38), date, night = true, nextAlarm = "Wed 6:30 AM"))

    @Test
    fun nightNextAlarmSunriseDim() = show(
        ClockUiState(
            Fixtures.time12(2, 38), date, night = true, nightOutline = NightOutline.DIM, nextAlarm = "Wed 6:30 AM",
            nextAlarmSunrise = true,
        ),
    )

    @Test
    fun night24Hour() = show(ClockUiState(Fixtures.time24(23, 41), date, night = true))

    @Test
    fun sunrise10Percent() = show(
        ClockUiState(
            Fixtures.time12(6, 30), "Wednesday, November 25", nextAlarm = "Thu 6:30 AM", forecast = Fixtures.forecast,
            sunriseOverlayAlpha = 0.9f,
            sunriseActive = true,
        ),
        bg = "magic-island-sunset",
    )

    @Test
    fun sunrise60Percent() = show(
        ClockUiState(
            Fixtures.time12(6, 36), "Wednesday, November 25", nextAlarm = "Thu 6:30 AM", forecast = Fixtures.forecast,
            sunriseOverlayAlpha = 0.9f * 0.4f,
            sunriseActive = true,
        ),
        bg = "magic-island-sunset",
    )
}
