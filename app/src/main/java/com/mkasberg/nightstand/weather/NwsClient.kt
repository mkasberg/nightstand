package com.mkasberg.nightstand.weather

import com.mkasberg.nightstand.model.TemperatureUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** One National Weather Service forecast period (12 hours, day and night alternating; or 1 hour, hourly). */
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

/** A temperature in the unit its source reported it in. */
data class Temperature(val value: Double, val unit: TemperatureUnit)

/** A station's latest observation. [temperature] is null when the station did not report one. */
data class Observation(val station: String, val timestamp: Instant, val temperature: Temperature?)

/**
 * Client for api.weather.gov. Every fetch throws [IOException] (or a serialization exception) on any
 * failure. A location's `/points` lookup and nearest station are cached in memory after first use and
 * dropped when a fetch for that location fails.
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
    @Serializable private data class PointsProps(
        val forecast: String,
        val forecastHourly: String? = null,
        val observationStations: String? = null,
    )
    @Serializable private data class ForecastResponse(val properties: ForecastProps)
    @Serializable private data class ForecastProps(val periods: List<NwsPeriod> = emptyList())
    @Serializable private data class StationsResponse(val features: List<StationFeature> = emptyList())
    @Serializable private data class StationFeature(val properties: StationProps)
    @Serializable private data class StationProps(val stationIdentifier: String)
    @Serializable private data class ObservationResponse(val properties: ObservationProps)
    @Serializable private data class ObservationProps(val timestamp: String, val temperature: QuantitativeValue? = null)
    @Serializable private data class QuantitativeValue(val value: Double? = null, val unitCode: String = "")

    private val points = ConcurrentHashMap<String, PointsProps>()
    private val stations = ConcurrentHashMap<String, String>()

    /** The 12-hour forecast periods, starting with the current one. */
    suspend fun fetchPeriods(lat: Double, lon: Double): List<NwsPeriod> = cached(lat, lon) { key ->
        get(point(key).forecast.toHttpUrl()) { body -> parsePeriods(body) }
    }

    /** The hourly forecast periods, starting with (about) the current hour. */
    suspend fun fetchHourlyPeriods(lat: Double, lon: Double): List<NwsPeriod> = cached(lat, lon) { key ->
        val url = point(key).forecastHourly ?: throw IOException("NWS point $key has no hourly forecast")
        get(url.toHttpUrl()) { body -> parsePeriods(body) }
    }

    /** The latest observation from the location's nearest station (the first NWS lists). */
    suspend fun fetchLatestObservation(lat: Double, lon: Double): Observation = cached(lat, lon) { key ->
        val station = stations[key] ?: nearestStation(key).also { stations[key] = it }
        val url = baseUrl.newBuilder().addPathSegment("stations").addPathSegment(station)
            .addPathSegments("observations/latest").build()
        get(url) { body ->
            val props = json.decodeFromString(ObservationResponse.serializer(), body).properties
            val temp = props.temperature?.value?.let { v ->
                Temperature(v, if (props.temperature.unitCode.endsWith("degF")) TemperatureUnit.F else TemperatureUnit.C)
            }
            Observation(station, OffsetDateTime.parse(props.timestamp).toInstant(), temp)
        }
    }

    /** Runs [fetch] for the location's point key, dropping that location's cached lookups if it fails. */
    private suspend fun <T> cached(lat: Double, lon: Double, fetch: suspend (String) -> T): T {
        val key = pointKey(lat, lon)
        return try {
            fetch(key)
        } catch (e: Exception) {
            points.remove(key)
            stations.remove(key)
            throw e
        }
    }

    private suspend fun point(key: String): PointsProps = points[key]
        ?: get(baseUrl.newBuilder().addPathSegments("points/$key").build()) { body ->
            json.decodeFromString(PointsResponse.serializer(), body).properties
        }.also { points[key] = it }

    private suspend fun nearestStation(key: String): String {
        val url = point(key).observationStations ?: throw IOException("NWS point $key has no observation stations")
        return get(url.toHttpUrl()) { body ->
            json.decodeFromString(StationsResponse.serializer(), body).features.firstOrNull()?.properties?.stationIdentifier
                ?: throw IOException("NWS lists no observation stations for $key")
        }
    }

    private fun parsePeriods(body: String) = json.decodeFromString(ForecastResponse.serializer(), body).properties.periods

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
