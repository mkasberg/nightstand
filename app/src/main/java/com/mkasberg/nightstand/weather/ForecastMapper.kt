package com.mkasberg.nightstand.weather

import com.mkasberg.nightstand.model.TemperatureUnit
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

/** Forecast for one calendar day. [high] is null when no daytime period remains ("—" in the UI). */
data class DayForecast(
    val high: Int?,
    val low: Int?,
    val icon: WeatherIcon,
    val shortForecast: String,
    val description: String,
)

/**
 * What the weather panel shows. Temperatures are already in [unit]. [current] is the temperature now
 * (null when neither an observation nor the hourly forecast had one).
 */
data class Forecast(
    val today: DayForecast,
    val tomorrow: DayForecast,
    val unit: TemperatureUnit,
    val current: Int? = null,
)

/** Builds a [Forecast] from NWS periods. */
object ForecastMapper {
    /** An observation older than this is not "current"; the hourly forecast is used instead. */
    val MAX_OBSERVATION_AGE: Duration = Duration.ofMinutes(90)

    const val TODAY_DESCRIPTION_MAX = 90
    /** Generous: the UI wraps tomorrow to two lines and ellipsizes to fit beside the clock. */
    const val TOMORROW_DESCRIPTION_MAX = 120

    /**
     * "Today" is the calendar day at [now] at the forecast location (the periods' UTC offset), so it changes
     * over at midnight, not when the next period starts:
     * - Periods that ended at or before [now] are dropped first. NWS rebuilds the period list on a schedule
     *   and the API is cached for up to an hour, so a fetch shortly after 6 AM (or 6 PM) often still leads
     *   with the period that just ended.
     * - If a daytime period starting today remains (any time from midnight until about 6 PM), today's high
     *   is it and today's low is the night after it. An early-morning "Overnight" (or a stale "Tonight" from
     *   yesterday evening) before it belongs to the night that is ending, so it is skipped.
     * - Otherwise (the evening): no daytime is left, so today's high is null and the low/icon/text come from
     *   the night period now under way.
     * - Tomorrow is the next daytime period after today's (or the first one in the evening) and the night
     *   after it.
     * Returns null if there is not enough data (nothing for today or no daytime period for tomorrow).
     *
     * Descriptions: today uses the first one or two sentences of `detailedForecast` that fit in
     * [TODAY_DESCRIPTION_MAX] chars; tomorrow is `shortForecast` (truncated at [TOMORROW_DESCRIPTION_MAX]).
     */
    fun map(periods: List<NwsPeriod>, unit: TemperatureUnit, now: Instant, current: Temperature? = null): Forecast? {
        val live = periods.filter { p -> parse(p.endTime)?.toInstant()?.isAfter(now) ?: true }
        val first = live.firstOrNull() ?: return null
        val offset = (parse(first.startTime) ?: parse(first.endTime))?.offset
        val today = offset?.let { now.atOffset(it).toLocalDate() }
        val firstDayIndex = live.indexOfFirst { it.isDaytime }
        val firstDay = live.getOrNull(firstDayIndex)
        val startsToday = when {
            firstDay == null -> false
            today == null -> firstDayIndex == 0 // No usable times: fall back to period order.
            else -> parse(firstDay.startTime)?.toLocalDate() == today
        }
        val todayDayIndex = if (startsToday) firstDayIndex else -1
        val todayDay = live.getOrNull(todayDayIndex)
        val todayNight = if (todayDay != null) live.getOrNull(todayDayIndex + 1)?.takeIf { !it.isDaytime } else first.takeIf { !it.isDaytime }
        val lead = todayDay ?: todayNight ?: return null
        val tomorrowDayIndex = if (todayDay != null) {
            live.withIndex().firstOrNull { (i, p) -> i > todayDayIndex && p.isDaytime }?.index ?: -1
        } else {
            firstDayIndex
        }
        val tomorrowDay = live.getOrNull(tomorrowDayIndex) ?: return null
        val tomorrowNight = live.getOrNull(tomorrowDayIndex + 1)?.takeIf { !it.isDaytime }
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
            current = current?.let { convert(it, unit) },
        )
    }

    private fun parse(time: String): OffsetDateTime? = runCatching { OffsetDateTime.parse(time) }.getOrNull()

    /** The observation's temperature, or null if it has none or is older than [MAX_OBSERVATION_AGE] at [now]. */
    fun observedTemperature(observation: Observation, now: Instant): Temperature? =
        observation.temperature?.takeIf { Duration.between(observation.timestamp, now) <= MAX_OBSERVATION_AGE }

    /** The temperature of the hourly period containing [now] (the first period if none does), or null if empty. */
    fun hourlyTemperature(hourly: List<NwsPeriod>, now: Instant): Temperature? {
        val period = hourly.firstOrNull { p ->
            runCatching {
                !now.isBefore(OffsetDateTime.parse(p.startTime).toInstant()) && now.isBefore(OffsetDateTime.parse(p.endTime).toInstant())
            }.getOrDefault(false)
        } ?: hourly.firstOrNull() ?: return null
        return Temperature(period.temperature.toDouble(), unitOf(period))
    }

    /** Converts the period temperature to [unit], rounding to a whole degree. */
    fun temp(period: NwsPeriod, unit: TemperatureUnit): Int =
        convert(Temperature(period.temperature.toDouble(), unitOf(period)), unit)

    /** Converts [t] to [unit], rounding to a whole degree. */
    fun convert(t: Temperature, unit: TemperatureUnit): Int = Math.round(
        when {
            t.unit == TemperatureUnit.F && unit == TemperatureUnit.C -> (t.value - 32) * 5.0 / 9.0
            t.unit == TemperatureUnit.C && unit == TemperatureUnit.F -> t.value * 9.0 / 5.0 + 32
            else -> t.value
        },
    ).toInt()

    private fun unitOf(period: NwsPeriod) =
        if (period.temperatureUnit.equals("C", ignoreCase = true)) TemperatureUnit.C else TemperatureUnit.F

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
