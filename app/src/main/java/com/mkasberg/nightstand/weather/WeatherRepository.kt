package com.mkasberg.nightstand.weather

import com.mkasberg.nightstand.model.TemperatureUnit
import com.mkasberg.nightstand.model.WeatherLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Holds the forecast to display. Any failure, missing location, or data older than [MAX_AGE]
 * yields null (the UI hides the weather rather than show stale data).
 * The periodic trigger (every [REFRESH_INTERVAL]) lives in the system layer.
 */
class WeatherRepository(
    private val nws: NwsClient,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val _forecast = MutableStateFlow<Forecast?>(null)
    val forecast: StateFlow<Forecast?> = _forecast.asStateFlow()

    private var periods: List<NwsPeriod>? = null
    private var fetchedAt: Instant? = null

    /**
     * Fetches the forecast for [location] in [unit]; failures clear the forecast. Returns the failure, or
     * null on success (a null [location] counts as success: there is nothing to retry).
     */
    suspend fun refresh(location: WeatherLocation?, unit: TemperatureUnit): Exception? {
        if (location == null) {
            clear()
            return null
        }
        return try {
            val fetched = nws.fetchPeriods(location.lat, location.lon)
            val mapped = ForecastMapper.map(fetched, unit)
            if (mapped == null) {
                clear()
                IllegalStateException("NWS returned too few forecast periods (${fetched.size})")
            } else {
                periods = fetched
                fetchedAt = clock.instant()
                _forecast.value = mapped
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            clear()
            e
        }
    }

    /** Re-maps the last successful fetch after the temperature unit setting changed. */
    fun changeUnit(unit: TemperatureUnit) {
        val p = periods ?: return
        if (_forecast.value != null) _forecast.value = ForecastMapper.map(p, unit)
    }

    /** Clears the forecast if the last success is older than [MAX_AGE]. Call from a UI/timer tick. */
    fun expireIfStale() {
        val at = fetchedAt ?: return
        if (Duration.between(at, clock.instant()) > MAX_AGE) clear()
    }

    private fun clear() {
        periods = null
        fetchedAt = null
        _forecast.value = null
    }

    companion object {
        val REFRESH_INTERVAL: Duration = Duration.ofMinutes(30)
        val MAX_AGE: Duration = Duration.ofHours(3)
    }
}
