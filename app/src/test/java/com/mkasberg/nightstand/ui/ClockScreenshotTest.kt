package com.mkasberg.nightstand.ui

import com.mkasberg.nightstand.background.Holiday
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

    private fun showHoliday(holiday: Holiday, date: String, state: (ClockUiState) -> ClockUiState = { it }) {
        val painter = Fixtures.background(holiday)
        val ui = ClockUiState(
            Fixtures.time12(12, 48), date, nextAlarm = "Wed 6:30 AM", forecast = Fixtures.forecast, holidayName = holiday.displayName,
        )
        paparazzi.snapshot { NightstandTheme { ClockScreen(state(ui), painter, onTap = {}) } }
    }

    // One per holiday, at the widest time: every painting must leave the clock readable.
    @Test fun holidayChristmas() = showHoliday(Holiday.CHRISTMAS, "Friday, December 25")
    @Test fun holidayMaryMotherOfGod() = showHoliday(Holiday.MARY_MOTHER_OF_GOD, "Friday, January 1")
    @Test fun holidayEpiphany() = showHoliday(Holiday.EPIPHANY, "Sunday, January 3")
    @Test fun holidayJoseph() = showHoliday(Holiday.SAINT_JOSEPH, "Friday, March 19")
    @Test fun holidayAnnunciation() = showHoliday(Holiday.ANNUNCIATION, "Monday, April 5")
    @Test fun holidayEaster() = showHoliday(Holiday.EASTER, "Sunday, March 28")
    @Test fun holidayAscension() = showHoliday(Holiday.ASCENSION, "Sunday, May 9")
    @Test fun holidayPentecost() = showHoliday(Holiday.PENTECOST, "Sunday, May 16")
    @Test fun holidayTrinity() = showHoliday(Holiday.TRINITY, "Sunday, May 23")
    @Test fun holidayCorpusChristi() = showHoliday(Holiday.CORPUS_CHRISTI, "Sunday, May 30")
    @Test fun holidaySacredHeart() = showHoliday(Holiday.SACRED_HEART, "Friday, June 4")
    @Test fun holidayJohnTheBaptist() = showHoliday(Holiday.JOHN_THE_BAPTIST, "Thursday, June 24")
    @Test fun holidayPeterAndPaul() = showHoliday(Holiday.PETER_AND_PAUL, "Tuesday, June 29")
    @Test fun holidayAssumption() = showHoliday(Holiday.ASSUMPTION, "Sunday, August 15")
    @Test fun holidayAllSaints() = showHoliday(Holiday.ALL_SAINTS, "Monday, November 1")
    @Test fun holidayChristTheKing() = showHoliday(Holiday.CHRIST_THE_KING, "Sunday, November 21")
    @Test fun holidayImmaculateConception() = showHoliday(Holiday.IMMACULATE_CONCEPTION, "Wednesday, December 8")

    /** Without weather the clock stays where it is. */
    @Test fun holiday24HourNoWeather() =
        showHoliday(Holiday.CHRISTMAS, "Friday, December 25") { it.copy(time = Fixtures.time24(20, 48), forecast = null, nextAlarm = null) }

    @Test fun holidaySunrise() = showHoliday(Holiday.EASTER, "Sunday, March 28") {
        it.copy(sunriseOverlayAlpha = 0.36f, sunriseActive = true)
    }

    /** Night mode is the same on a holiday. */
    @Test fun holidayNight() = showHoliday(Holiday.CHRISTMAS, "Friday, December 25") { it.copy(night = true) }
}
