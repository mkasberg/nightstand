package com.mkasberg.nightstand.weather

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.TemperatureUnit
import com.mkasberg.nightstand.model.WeatherLocation
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

class WeatherRepositoryTest {
    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId) = this
        override fun instant() = now
    }

    private lateinit var server: MockWebServer
    private lateinit var repo: WeatherRepository
    private val clock = MutableClock(Instant.parse("2026-11-24T20:00:00Z"))
    private val loc = WeatherLocation("Denver", "Colorado", 39.7392, -104.9847)
    @Volatile private var failing = false
    @Volatile private var observation: String? = null
    @Volatile private var hourlyFailing = false
    private fun fixture(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()

    @Before fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (failing) return MockResponse().setResponseCode(500)
                val path = request.path!!
                return when {
                    path.startsWith("/points/") ->
                        MockResponse().setBody(fixture("nws_points_denver.json").replace("%BASE%", server.url("/").toString().trimEnd('/')))
                    path.endsWith("/stations") -> MockResponse().setBody(fixture("nws_stations_denver.json"))
                    path.startsWith("/stations/") ->
                        MockResponse().setBody(observation ?: fixture("nws_observation_denver.json"))
                    path.endsWith("/forecast/hourly") ->
                        if (hourlyFailing) MockResponse().setResponseCode(500) else MockResponse().setBody(fixture("nws_forecast_hourly_denver.json"))
                    else -> MockResponse().setBody(fixture("nws_forecast_denver.json"))
                }
            }
        }
        server.start()
        repo = WeatherRepository(NwsClient(com.mkasberg.nightstand.testing.testHttpClient(), "t", server.url("/")), clock)
    }
    @After fun tearDown() { server.shutdown() }

    @Test fun startsNull() { assertThat(repo.forecast.value).isNull() }

    @Test fun refreshPublishesForecast() = runBlocking<Unit> {
        repo.refresh(loc, TemperatureUnit.F)
        assertThat(repo.forecast.value!!.tomorrow.high).isEqualTo(54)
    }

    @Test fun currentTemperatureFromFreshObservation() = runBlocking<Unit> {
        repo.refresh(loc, TemperatureUnit.F)
        assertThat(repo.forecast.value!!.current).isEqualTo(47) // 8.3 °C
        repo.changeUnit(TemperatureUnit.C)
        assertThat(repo.forecast.value!!.current).isEqualTo(8)
    }

    @Test fun staleObservationFallsBackToHourly() = runBlocking<Unit> {
        observation = """{"properties":{"timestamp":"2026-11-24T18:00:00+00:00","temperature":{"unitCode":"wmoUnit:degC","value":8.3}}}"""
        repo.refresh(loc, TemperatureUnit.F)
        assertThat(repo.forecast.value!!.current).isEqualTo(49) // the 13:00–14:00 MST hour
    }

    @Test fun missingObservationTemperatureFallsBackToHourly() = runBlocking<Unit> {
        observation = """{"properties":{"timestamp":"2026-11-24T19:53:00+00:00","temperature":{"unitCode":"wmoUnit:degC","value":null}}}"""
        repo.refresh(loc, TemperatureUnit.F)
        assertThat(repo.forecast.value!!.current).isEqualTo(49)
    }

    @Test fun currentTemperatureFailureStillShowsForecast() = runBlocking<Unit> {
        observation = "nope"
        hourlyFailing = true
        assertThat(repo.refresh(loc, TemperatureUnit.F)).isNull()
        assertThat(repo.forecast.value!!.current).isNull()
        assertThat(repo.forecast.value!!.tomorrow.high).isEqualTo(54)
    }

    @Test fun refreshReportsSuccessAndFailure() = runBlocking<Unit> {
        assertThat(repo.refresh(loc, TemperatureUnit.F)).isNull()
        assertThat(repo.refresh(null, TemperatureUnit.F)).isNull()
        failing = true
        assertThat(repo.refresh(loc, TemperatureUnit.F)).isNotNull()
    }

    @Test fun failureKeepsRecentForecastUntilTwoHoursOld() = runBlocking<Unit> {
        repo.refresh(loc, TemperatureUnit.F)
        val shown = repo.forecast.value
        failing = true
        clock.now = clock.now.plus(Duration.ofMinutes(119))
        repo.refresh(loc, TemperatureUnit.F)
        assertThat(repo.forecast.value).isEqualTo(shown)
        clock.now = clock.now.plus(Duration.ofMinutes(1))
        repo.refresh(loc, TemperatureUnit.F)
        assertThat(repo.forecast.value).isNull()
    }

    @Test fun failureForANewLocationClearsTheOldForecast() = runBlocking<Unit> {
        repo.refresh(loc, TemperatureUnit.F)
        failing = true
        repo.refresh(WeatherLocation("Boulder", "Colorado", 40.015, -105.2705), TemperatureUnit.F)
        assertThat(repo.forecast.value).isNull()
        // ...and going back to the first location does not bring the cleared forecast back.
        repo.refresh(loc, TemperatureUnit.F)
        assertThat(repo.forecast.value).isNull()
    }

    @Test fun recoversAfterFailure() = runBlocking<Unit> {
        failing = true
        repo.refresh(loc, TemperatureUnit.F)
        assertThat(repo.forecast.value).isNull()
        failing = false
        repo.refresh(loc, TemperatureUnit.F)
        assertThat(repo.forecast.value).isNotNull()
    }

    @Test fun noLocationClears() = runBlocking<Unit> {
        repo.refresh(loc, TemperatureUnit.F)
        repo.refresh(null, TemperatureUnit.F)
        assertThat(repo.forecast.value).isNull()
    }

    @Test fun staleAtTwoHoursIsCleared() = runBlocking<Unit> {
        repo.refresh(loc, TemperatureUnit.F)
        clock.now = clock.now.plus(Duration.ofHours(2)).minusSeconds(1)
        repo.tick()
        assertThat(repo.forecast.value).isNotNull()
        clock.now = clock.now.plusSeconds(1)
        repo.tick()
        assertThat(repo.forecast.value).isNull()
    }

    @Test fun tickMovesTodayOnAtMidnightWithoutFetching() = runBlocking<Unit> {
        clock.now = Instant.parse("2026-11-25T06:30:00Z") // 11:30 PM MST Tuesday
        repo.refresh(loc, TemperatureUnit.F)
        assertThat(repo.forecast.value!!.today.high).isNull()
        assertThat(repo.forecast.value!!.today.low).isEqualTo(26)
        val before = server.requestCount
        clock.now = Instant.parse("2026-11-25T07:30:00Z") // 12:30 AM MST Wednesday
        repo.tick()
        assertThat(repo.forecast.value!!.today.high).isEqualTo(54)
        assertThat(repo.forecast.value!!.today.low).isEqualTo(28)
        assertThat(repo.forecast.value!!.tomorrow.high).isEqualTo(58)
        assertThat(server.requestCount).isEqualTo(before)
    }

    @Test fun changeUnitRemapsWithoutFetching() = runBlocking<Unit> {
        repo.refresh(loc, TemperatureUnit.F)
        val before = server.requestCount
        repo.changeUnit(TemperatureUnit.C)
        assertThat(repo.forecast.value!!.unit).isEqualTo(TemperatureUnit.C)
        assertThat(repo.forecast.value!!.tomorrow.high).isEqualTo(12)
        assertThat(server.requestCount).isEqualTo(before)
    }

    @Test fun constants() {
        assertThat(WeatherRepository.REFRESH_INTERVAL).isEqualTo(Duration.ofMinutes(30))
        assertThat(WeatherRepository.MAX_AGE).isEqualTo(Duration.ofHours(2))
    }
}
