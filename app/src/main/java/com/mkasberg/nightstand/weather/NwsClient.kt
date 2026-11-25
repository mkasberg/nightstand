package com.mkasberg.nightstand.weather

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** One National Weather Service forecast period (12 hours; day and night alternate). */
@Serializable
data class NwsPeriod(
    val number: Int = 0,
    val name: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val isDaytime: Boolean,
    val temperature: Int,
    val temperatureUnit: String = "F",
    val shortForecast: String = "",
    val detailedForecast: String = "",
)

/**
 * Client for api.weather.gov. [fetchPeriods] throws [IOException] (or a serialization exception) on any
 * failure. The forecast URL for a location is cached in memory after the first `/points` lookup and
 * dropped when fetching it fails.
 *
 * @param userAgent e.g. "Nightstand/0.1.0 (github.com/mkasberg/nightstand)"; see [userAgentFor].
 */
class NwsClient(
    private val client: OkHttpClient,
    private val userAgent: String,
    private val baseUrl: HttpUrl = "https://api.weather.gov/".toHttpUrl(),
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    @Serializable private data class PointsResponse(val properties: PointsProps)
    @Serializable private data class PointsProps(val forecast: String)
    @Serializable private data class ForecastResponse(val properties: ForecastProps)
    @Serializable private data class ForecastProps(val periods: List<NwsPeriod> = emptyList())

    private val forecastUrls = ConcurrentHashMap<String, String>()

    suspend fun fetchPeriods(lat: Double, lon: Double): List<NwsPeriod> {
        val key = pointKey(lat, lon)
        val forecastUrl = forecastUrls[key] ?: lookupForecastUrl(key).also { forecastUrls[key] = it }
        return try {
            get(forecastUrl.toHttpUrl()) { body ->
                json.decodeFromString(ForecastResponse.serializer(), body).properties.periods
            }
        } catch (e: Exception) {
            forecastUrls.remove(key)
            throw e
        }
    }

    private suspend fun lookupForecastUrl(key: String): String =
        get(baseUrl.newBuilder().addPathSegments("points/$key").build()) { body ->
            json.decodeFromString(PointsResponse.serializer(), body).properties.forecast
        }

    private suspend fun <T> get(url: HttpUrl, parse: (String) -> T): T {
        val request = Request.Builder().url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/geo+json")
            .build()
        return client.newCall(request).await().use { resp ->
            if (!resp.isSuccessful) throw IOException("NWS HTTP ${resp.code} for $url")
            parse(resp.body.string())
        }
    }

    companion object {
        /** "lat,lon" rounded to 4 decimals, as NWS requires. */
        fun pointKey(lat: Double, lon: Double): String =
            String.format(Locale.US, "%.4f,%.4f", lat, lon)

        fun userAgentFor(versionName: String) = "Nightstand/$versionName (github.com/mkasberg/nightstand)"
    }
}
