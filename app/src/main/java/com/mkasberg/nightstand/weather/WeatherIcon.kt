package com.mkasberg.nightstand.weather

/** Our own weather icon set. */
enum class WeatherIcon {
    SUNNY, CLEAR_NIGHT, PARTLY_CLOUDY, MOSTLY_CLOUDY, CLOUDY, RAIN, SHOWERS, THUNDERSTORM, SNOW, SLEET, FOG, WINDY, HAZE,
}

/** Maps NWS `shortForecast` text to a [WeatherIcon]. */
object WeatherIconMapper {
    /**
     * Only the first clause (before " then ") counts. Precedence within it: thunderstorms, freezing
     * rain/sleet/ice (rain with snow is also SLEET), snow, showers, rain/drizzle, fog, haze/smoke/dust,
     * then sky cover (partly, mostly cloudy, cloudy), then sunny/clear (CLEAR_NIGHT when not [isDaytime]),
     * then wind only. Unknown text maps to CLOUDY.
     */
    fun map(shortForecast: String, isDaytime: Boolean = true): WeatherIcon {
        val s = shortForecast.lowercase().substringBefore(" then ").trim()
        fun has(vararg words: String) = words.any { s.contains(it) }
        val sunnyOrClear = { if (isDaytime) WeatherIcon.SUNNY else WeatherIcon.CLEAR_NIGHT }
        return when {
            has("thunder", "t-storm") -> WeatherIcon.THUNDERSTORM
            has("freezing", "sleet", "ice pellets", "wintry mix", "ice ") || s.endsWith("ice") -> WeatherIcon.SLEET
            has("snow") && has("rain", "drizzle") -> WeatherIcon.SLEET
            has("snow", "flurries", "blizzard") -> WeatherIcon.SNOW
            has("showers") -> WeatherIcon.SHOWERS
            has("rain", "drizzle") -> WeatherIcon.RAIN
            has("fog") -> WeatherIcon.FOG
            has("haze", "smoke", "dust") -> WeatherIcon.HAZE
            has("partly", "increasing clouds", "decreasing clouds", "becoming cloudy", "becoming sunny", "clearing") -> WeatherIcon.PARTLY_CLOUDY
            has("mostly cloudy", "considerably cloudy") -> WeatherIcon.MOSTLY_CLOUDY
            has("cloudy", "overcast") -> WeatherIcon.CLOUDY
            has("sunny", "clear", "fair") -> sunnyOrClear()
            has("windy", "breezy", "blustery", "wind") -> WeatherIcon.WINDY
            else -> WeatherIcon.CLOUDY
        }
    }
}
