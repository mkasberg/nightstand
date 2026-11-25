package com.mkasberg.nightstand.weather

import com.mkasberg.nightstand.model.WeatherLocation
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** A geocoder match. */
data class Place(
    val name: String,
    val state: String?,
    val lat: Double,
    val lon: Double,
    val postcodes: List<String> = emptyList(),
) {
    fun toLocation() = WeatherLocation(name, state, lat, lon)
}

/**
 * Searches US places with the Open-Meteo geocoder, which does not index ZIP codes, so a 5-digit ZIP is
 * looked up with Zippopotam.us instead. Neither needs a key.
 */
class GeocodingClient(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://geocoding-api.open-meteo.com/".toHttpUrl(),
    private val zipBaseUrl: HttpUrl = "https://api.zippopotam.us/".toHttpUrl(),
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    @Serializable
    private data class Response(val results: List<Result> = emptyList())

    @Serializable
    private data class Result(
        val name: String,
        val latitude: Double,
        val longitude: Double,
        val admin1: String? = null,
        val postcodes: List<String> = emptyList(),
    )

    @Serializable
    private data class ZipResponse(val places: List<ZipPlace> = emptyList())

    @Serializable
    private data class ZipPlace(
        @SerialName("place name") val name: String,
        val latitude: String,
        val longitude: String,
        val state: String? = null,
    )

    /**
     * Searches [query] (city, "City, ST" or a 5-digit ZIP). Blank query returns an empty list.
     * Returns a failure for network or HTTP errors.
     */
    suspend fun search(query: String): kotlin.Result<List<Place>> {
        val name = normalizeQuery(query)
        if (name.isEmpty()) return kotlin.Result.success(emptyList())
        if (ZIP.matches(name)) return searchZip(name)
        return try {
            val url = baseUrl.newBuilder().addPathSegments("v1/search")
                .addQueryParameter("name", name)
                .addQueryParameter("countryCode", "US")
                .addQueryParameter("count", "10")
                .addQueryParameter("language", "en")
                .addQueryParameter("format", "json")
                .build()
            client.newCall(Request.Builder().url(url).build()).await().use { resp ->
                if (!resp.isSuccessful) throw IOException("Geocoding HTTP ${resp.code}")
                val body = resp.body.string()
                val parsed = json.decodeFromString(Response.serializer(), body)
                kotlin.Result.success(parsed.results.map { Place(it.name, it.admin1, it.latitude, it.longitude, it.postcodes) })
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            kotlin.Result.failure(e)
        }
    }

    /** Looks up a ZIP with Zippopotam.us; an unknown ZIP (HTTP 404) is an empty result. */
    private suspend fun searchZip(zip: String): kotlin.Result<List<Place>> = try {
        val url = zipBaseUrl.newBuilder().addPathSegments("us/$zip").build()
        client.newCall(Request.Builder().url(url).build()).await().use { resp ->
            if (resp.code == 404) return kotlin.Result.success(emptyList())
            if (!resp.isSuccessful) throw IOException("ZIP lookup HTTP ${resp.code}")
            val parsed = json.decodeFromString(ZipResponse.serializer(), resp.body.string())
            kotlin.Result.success(
                parsed.places.map { Place(it.name, it.state, it.latitude.toDouble(), it.longitude.toDouble(), listOf(zip)) },
            )
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        kotlin.Result.failure(e)
    }

    companion object {
        private val ZIP = Regex("""^\d{5}$""")
        private val STATES = setOf(
            "AL", "AK", "AZ", "AR", "CA", "CO", "CT", "DE", "DC", "FL", "GA", "HI", "ID", "IL", "IN", "IA", "KS",
            "KY", "LA", "ME", "MD", "MA", "MI", "MN", "MS", "MO", "MT", "NE", "NV", "NH", "NJ", "NM", "NY", "NC",
            "ND", "OH", "OK", "OR", "PA", "RI", "SC", "SD", "TN", "TX", "UT", "VT", "VA", "WA", "WV", "WI", "WY",
            "PR", "GU", "VI", "AS", "MP",
        )
        private val TRAILING_STATE = Regex("""^(.*?\S)\s*(?:,\s*|\s+)([A-Za-z]{2})\.?$""")

        /**
         * Sends only the city or ZIP: a trailing ", ST" / " ST" US state abbreviation is stripped
         * ("Denver, CO" becomes "Denver"); a 5-digit ZIP is unchanged.
         */
        fun normalizeQuery(query: String): String {
            val q = query.trim().replace(Regex("\\s+"), " ")
            if (ZIP.matches(q)) return q
            val m = TRAILING_STATE.matchEntire(q) ?: return q
            val (city, st) = m.destructured
            return if (st.uppercase() in STATES) city.trimEnd(',', ' ') else q
        }
    }
}
