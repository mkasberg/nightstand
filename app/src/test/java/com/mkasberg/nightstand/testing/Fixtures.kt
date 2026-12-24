package com.mkasberg.nightstand.testing

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import com.mkasberg.nightstand.background.Holiday
import com.mkasberg.nightstand.format.ClockFormat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.AlarmSound
import com.mkasberg.nightstand.model.TemperatureUnit
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.weather.DayForecast
import com.mkasberg.nightstand.weather.Forecast
import com.mkasberg.nightstand.weather.WeatherIcon
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Deterministic test data shared by the screenshot tests. */
object Fixtures {
    /** Decodes a bundled background straight from the assets folder (unit tests run in the app module dir). */
    fun background(name: String): Painter = asset("backgrounds/$name.jpg")

    /** The painting of [holiday], as the clock shows it. */
    fun background(holiday: Holiday): Painter = asset("holidays/${holiday.image}.jpg")

    private fun asset(path: String): Painter {
        val file = File("src/main/assets/$path")
        val bitmap = file.inputStream().use { BitmapFactory.decodeStream(it) }
            ?: error("cannot decode ${file.absolutePath}")
        return BitmapPainter(bitmap.asImageBitmap())
    }

    val forecast = Forecast(
        today = DayForecast(52, 31, WeatherIcon.SUNNY, "Mostly Sunny", "Mostly sunny and breezy. Northwest wind 10 to 15 mph."),
        tomorrow = DayForecast(41, 24, WeatherIcon.SNOW, "Chance Snow Showers", "Chance of snow showers after noon."),
        unit = TemperatureUnit.F,
        current = 47,
    )

    val shortForecast = Forecast(
        today = DayForecast(52, 31, WeatherIcon.SUNNY, "Sunny", "Sunny."),
        tomorrow = DayForecast(41, 24, WeatherIcon.CLOUDY, "Cloudy", "Cloudy"),
        unit = TemperatureUnit.F,
        current = 50,
    )

    val longForecast = Forecast(
        today = DayForecast(
            68, 49, WeatherIcon.THUNDERSTORM, "Showers And Thunderstorms",
            "Showers and thunderstorms likely, mainly after noon, some possibly severe with heavy rain. Gusty winds.",
        ),
        tomorrow = DayForecast(
            63, 47, WeatherIcon.SHOWERS, "Chance Showers And Thunderstorms then Mostly Cloudy",
            "Chance Showers And Thunderstorms then Mostly Cloudy",
        ),
        unit = TemperatureUnit.F,
        current = 64,
    )

    val today: LocalDate = LocalDate.of(2026, 11, 24)

    private fun alarm(
        id: String, h: Int, m: Int, label: String, schedule: AlarmSchedule, wake: WakeMethod, enabled: Boolean = true,
    ) = Alarm(id, h, m, label, enabled, schedule, wake)

    val alarms = listOf(
        alarm(
            "a", 6, 30, "Work days", AlarmSchedule.Repeating(AlarmSchedule.WEEKDAYS),
            WakeMethod.Sound(AlarmSound.Bundled("bit-quest")),
        ),
        alarm("b", 8, 0, "Weekend", AlarmSchedule.Repeating(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)), WakeMethod.Sunrise(12)),
        alarm(
            "c", 5, 15, "Airport", AlarmSchedule.OneTime(LocalDate.of(2026, 11, 27)),
            WakeMethod.Sound(AlarmSound.Bundled("classic-beep")),
        ),
        alarm("d", 7, 0, "Every day", AlarmSchedule.Repeating(AlarmSchedule.ALL_DAYS), WakeMethod.Sunrise(10), enabled = false),
    )

    fun time12(h: Int, m: Int) = ClockFormat.time(LocalTime.of(h, m), false)
    fun time24(h: Int, m: Int) = ClockFormat.time(LocalTime.of(h, m), true)
}
