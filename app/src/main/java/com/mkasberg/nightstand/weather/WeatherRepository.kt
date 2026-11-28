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
 * Holds the forecast to display. A failed fetch keeps the last forecast for the same location, so brief
 * outages don't blank the weather; once that forecast is [MAX_AGE] old, or the location is missing or
 * changed, the forecast is null (the UI hides the weather rather than show old data).
 * The periodic trigger (every [REFRESH_INTERVAL]) lives in the system layer.
 */
class WeatherRepository(
    private val nws: NwsClient,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val _forecast = MutableStateFlow<Forecast?>(null)
    val forecast: StateFlow<Forecast?> = _forecast.asStateFlow()

    private var periods: List<NwsPeriod>? = null
    private var current: Temperature? = null
    private var unit: TemperatureUnit = TemperatureUnit.F
    private var fetchedAt: Instant? = null
    private var fetchedFor: WeatherLocation? = null

    /**
     * Fetches the forecast for [location] in [unit]. On failure the last forecast stays if it is for the same
     * location and younger than [MAX_AGE]; otherwise it is cleared. Returns the failure, or null on success
     * (a null [location] counts as success: there is nothing to retry).
     *
     * The current temperature is best effort and never fails the refresh: the nearest station's latest
     * observation, or the hourly forecast when that is missing or stale, or null if both fail.
     */
    suspend fun refresh(location: WeatherLocation?, unit: TemperatureUnit): Exception? {
        if (location == null) {
            clear()
            return null
        }
        return try {
            val fetched = nws.fetchPeriods(location.lat, location.lon)
            val currentTemp = currentTemperature(location)
            val mapped = ForecastMapper.map(fetched, unit, clock.instant(), currentTemp)
            if (mapped == null) {
                onFailure(location)
                IllegalStateException("NWS returned too few forecast periods (${fetched.size})")
            } else {
                periods = fetched
                current = currentTemp
                this.unit = unit
                fetchedAt = clock.instant()
                fetchedFor = location
                _forecast.value = mapped
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailure(location)
            e
        }
    }

    private suspend fun currentTemperature(location: WeatherLocation): Temperature? {
        val now = clock.instant()
        return attempt { ForecastMapper.observedTemperature(nws.fetchLatestObservation(location.lat, location.lon), now) }
            ?: attempt { ForecastMapper.hourlyTemperature(nws.fetchHourlyPeriods(location.lat, location.lon), now) }
    }

    private suspend fun <T> attempt(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun onFailure(location: WeatherLocation) {
        if (location != fetchedFor) clear() else tick()
    }

    /** Re-maps the last successful fetch after the temperature unit setting changed. */
    fun changeUnit(unit: TemperatureUnit) {
        this.unit = unit
        remap()
    }

    /**
     * Call from a UI/timer tick. Clears the forecast once the last success is [MAX_AGE] old; otherwise
     * re-maps it for the current time, so "today" moves on at midnight (and an ended period drops off)
     * without waiting for the next fetch.
     */
    fun tick() {
        val at = fetchedAt ?: return
        if (Duration.between(at, clock.instant()) >= MAX_AGE) clear() else remap()
    }

    private fun remap() {
        val p = periods ?: return
        if (_forecast.value == null) return
        val mapped = ForecastMapper.map(p, unit, clock.instant(), current)
        if (mapped != null && mapped != _forecast.value) _forecast.value = mapped
    }

    private fun clear() {
        periods = null
        current = null
        fetchedAt = null
        fetchedFor = null
        _forecast.value = null
    }

    companion object {
        val REFRESH_INTERVAL: Duration = Duration.ofMinutes(30)
        /** Shown only while younger than this, to ride out brief outages. */
        val MAX_AGE: Duration = Duration.ofHours(2)
    }
}
