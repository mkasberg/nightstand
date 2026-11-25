package com.mkasberg.nightstand.weather

import com.mkasberg.nightstand.model.TemperatureUnit

/** Forecast for one calendar day. [high] is null when no daytime period remains ("—" in the UI). */
data class DayForecast(
    val high: Int?,
    val low: Int?,
    val icon: WeatherIcon,
    val shortForecast: String,
    val description: String,
)

/** What the weather panel shows. Temperatures are already in [unit]. */
data class Forecast(val today: DayForecast, val tomorrow: DayForecast, val unit: TemperatureUnit)

/** Builds a [Forecast] from NWS periods. */
object ForecastMapper {
    const val TODAY_DESCRIPTION_MAX = 90
    /** Generous: the UI wraps tomorrow to two lines and ellipsizes to fit beside the clock. */
    const val TOMORROW_DESCRIPTION_MAX = 120

    /**
     * Periods alternate day/night starting at "now".
     * - First period is daytime: today's high is it, today's low is the following night period;
     *   tomorrow is the next daytime period and the night after it.
     * - First period is night (evening "Tonight" or early-morning "Overnight"): no daytime high is
     *   left, so today's high is null and the low/icon/text come from that night period; tomorrow is
     *   the next daytime period and the night after it.
     * Returns null if there is not enough data (no today period or no tomorrow daytime period).
     *
     * Descriptions: today uses the first one or two sentences of `detailedForecast` that fit in
     * [TODAY_DESCRIPTION_MAX] chars; tomorrow is `shortForecast` (truncated at [TOMORROW_DESCRIPTION_MAX]).
     */
    fun map(periods: List<NwsPeriod>, unit: TemperatureUnit): Forecast? {
        val first = periods.firstOrNull() ?: return null
        val todayDay = first.takeIf { it.isDaytime }
        val todayNight = if (todayDay != null) periods.getOrNull(1)?.takeIf { !it.isDaytime } else first
        val tomorrowDayIndex = periods.indexOfFirst { it.isDaytime && it !== first }
        if (tomorrowDayIndex < 0) return null
        val tomorrowDay = periods[tomorrowDayIndex]
        val tomorrowNight = periods.getOrNull(tomorrowDayIndex + 1)?.takeIf { !it.isDaytime }
        val lead = todayDay ?: first
        return Forecast(
            today = DayForecast(
                high = todayDay?.let { temp(it, unit) },
                low = todayNight?.let { temp(it, unit) },
                icon = WeatherIconMapper.map(lead.shortForecast, lead.isDaytime),
                shortForecast = lead.shortForecast,
                description = trimDescription(lead.detailedForecast.ifBlank { lead.shortForecast }, TODAY_DESCRIPTION_MAX),
            ),
            tomorrow = DayForecast(
                high = temp(tomorrowDay, unit),
                low = tomorrowNight?.let { temp(it, unit) },
                icon = WeatherIconMapper.map(tomorrowDay.shortForecast, true),
                shortForecast = tomorrowDay.shortForecast,
                description = trimDescription(tomorrowDay.shortForecast, TOMORROW_DESCRIPTION_MAX),
            ),
            unit = unit,
        )
    }

    /** Converts the period temperature to [unit], rounding to a whole degree. */
    fun temp(period: NwsPeriod, unit: TemperatureUnit): Int {
        val isF = !period.temperatureUnit.equals("C", ignoreCase = true)
        return when {
            isF && unit == TemperatureUnit.C -> Math.round((period.temperature - 32) * 5.0 / 9.0).toInt()
            !isF && unit == TemperatureUnit.F -> Math.round(period.temperature * 9.0 / 5.0 + 32).toInt()
            else -> period.temperature
        }
    }

    /**
     * Keeps whole sentences: the first sentence, plus the second if the result still fits in [max].
     * A first sentence longer than [max] is cut at a word boundary with an ellipsis.
     */
    fun trimDescription(text: String, max: Int): String {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        val sentences = Regex("""[^.!?]+[.!?]+(?=\s|$)|[^.!?]+$""").findAll(clean).map { it.value.trim() }.toList()
        if (sentences.isEmpty()) return ""
        var out = sentences[0]
        if (sentences.size > 1 && out.length + 1 + sentences[1].length <= max) out += " " + sentences[1]
        if (out.length <= max) return out
        val cut = out.take(max - 1).substringBeforeLast(' ', out.take(max - 1)).trimEnd(',', ';', ' ', '.')
        return "$cut…"
    }
}
