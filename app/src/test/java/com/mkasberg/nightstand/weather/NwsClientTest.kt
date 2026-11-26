package com.mkasberg.nightstand.weather

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

class NwsClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: NwsClient
    private fun fixture(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()
    private val ua = NwsClient.userAgentFor("0.1.0")
    @Volatile private var forecastCode = 200
    @Volatile private var observationCode = 200

    @Before fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path!!.startsWith("/points/") ->
                    MockResponse().setBody(fixture("nws_points_denver.json").replace("%BASE%", server.url("/").toString().trimEnd('/')))
                request.path!!.endsWith("/forecast/hourly") -> MockResponse().setBody(fixture("nws_forecast_hourly_denver.json"))
                request.path!!.endsWith("/stations") -> MockResponse().setBody(fixture("nws_stations_denver.json"))
                request.path!!.startsWith("/stations/") ->
                    if (observationCode == 200) MockResponse().setBody(fixture("nws_observation_denver.json")) else MockResponse().setResponseCode(observationCode)
                request.path!!.contains("/forecast") ->
                    if (forecastCode == 200) MockResponse().setBody(fixture("nws_forecast_denver.json")) else MockResponse().setResponseCode(forecastCode)
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
        client = NwsClient(com.mkasberg.nightstand.testing.testHttpClient(), ua, server.url("/"))
    }
    @After fun tearDown() { server.shutdown() }

    @Test fun userAgentFormat() {
        assertThat(ua).isEqualTo("Nightstand/0.1.0 (github.com/mkasberg/nightstand)")
    }

    @Test fun fetchesPeriodsAndSendsHeaders() = runBlocking<Unit> {
        val periods = client.fetchPeriods(39.73915, -104.9847)
        assertThat(periods).hasSize(6)
        assertThat(periods[0].name).isEqualTo("Tonight")
        assertThat(periods[0].isDaytime).isFalse()
        assertThat(periods[1].temperature).isEqualTo(54)
        assertThat(periods[1].shortForecast).isEqualTo("Sunny")
        val points = server.takeRequest()
        assertThat(points.path).isEqualTo("/points/39.7392,-104.9847")
        assertThat(points.getHeader("User-Agent")).isEqualTo(ua)
        assertThat(points.getHeader("Accept")).isEqualTo("application/geo+json")
        val fc = server.takeRequest()
        assertThat(fc.path).isEqualTo("/gridpoints/BOU/63,61/forecast")
        assertThat(fc.getHeader("User-Agent")).isEqualTo(ua)
        assertThat(fc.getHeader("Accept")).isEqualTo("application/geo+json")
    }

    @Test fun roundsCoordinatesToFourDecimals() {
        assertThat(NwsClient.pointKey(39.123456, -104.987654)).isEqualTo("39.1235,-104.9877")
        assertThat(NwsClient.pointKey(40.0, -75.0)).isEqualTo("40.0000,-75.0000")
    }

    @Test fun forecastUrlCachedPerLocation() = runBlocking<Unit> {
        client.fetchPeriods(39.7392, -104.9847)
        client.fetchPeriods(39.73921, -104.98471) // rounds to same key
        assertThat(server.requestCount).isEqualTo(3) // one points + two forecast
        client.fetchPeriods(40.0, -105.0)
        assertThat(server.requestCount).isEqualTo(5)
    }

    @Test fun cacheDroppedAfterForecastFailure() = runBlocking<Unit> {
        client.fetchPeriods(39.7392, -104.9847)
        forecastCode = 503
        runCatching { client.fetchPeriods(39.7392, -104.9847) }.also { assertThat(it.isFailure).isTrue() }
        forecastCode = 200
        client.fetchPeriods(39.7392, -104.9847)
        assertThat(server.requestCount).isEqualTo(2 + 1 + 2) // points,forecast | forecast(fail) | points,forecast
    }

    @Test fun fetchesHourlyPeriods() = runBlocking<Unit> {
        val periods = client.fetchHourlyPeriods(39.7392, -104.9847)
        assertThat(periods.map { it.temperature }).containsExactly(45, 49, 51).inOrder()
        server.takeRequest() // points
        assertThat(server.takeRequest().path).isEqualTo("/gridpoints/BOU/63,61/forecast/hourly")
    }

    @Test fun fetchesLatestObservationFromNearestStation() = runBlocking<Unit> {
        val obs = client.fetchLatestObservation(39.7392, -104.9847)
        assertThat(obs.station).isEqualTo("KBKF")
        assertThat(obs.timestamp).isEqualTo(java.time.Instant.parse("2026-11-24T19:53:00Z"))
        assertThat(obs.temperature).isEqualTo(Temperature(8.3, com.mkasberg.nightstand.model.TemperatureUnit.C))
        server.takeRequest() // points
        assertThat(server.takeRequest().path).isEqualTo("/gridpoints/BOU/63,61/stations")
        val latest = server.takeRequest()
        assertThat(latest.path).isEqualTo("/stations/KBKF/observations/latest")
        assertThat(latest.getHeader("User-Agent")).isEqualTo(ua)
    }

    @Test fun nullObservationTemperatureIsNull() = runBlocking<Unit> {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path!!.startsWith("/points/") ->
                    MockResponse().setBody(fixture("nws_points_denver.json").replace("%BASE%", server.url("/").toString().trimEnd('/')))
                request.path!!.endsWith("/stations") -> MockResponse().setBody(fixture("nws_stations_denver.json"))
                else -> MockResponse().setBody("""{"properties":{"timestamp":"2026-11-24T19:53:00+00:00","temperature":{"unitCode":"wmoUnit:degC","value":null}}}""")
            }
        }
        assertThat(client.fetchLatestObservation(39.7392, -104.9847).temperature).isNull()
    }

    @Test fun stationCachedAndDroppedAfterObservationFailure() = runBlocking<Unit> {
        client.fetchLatestObservation(39.7392, -104.9847)
        client.fetchLatestObservation(39.7392, -104.9847)
        assertThat(server.requestCount).isEqualTo(3 + 1) // points,stations,latest | latest
        observationCode = 503
        runCatching { client.fetchLatestObservation(39.7392, -104.9847) }.also { assertThat(it.isFailure).isTrue() }
        observationCode = 200
        client.fetchLatestObservation(39.7392, -104.9847)
        assertThat(server.requestCount).isEqualTo(4 + 1 + 3) // ... | latest(fail) | points,stations,latest
    }

    @Test fun pointsHttpErrorThrowsIOException() = runBlocking<Unit> {
        server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(404) }
        val r = runCatching { client.fetchPeriods(1.0, 2.0) }
        assertThat(r.exceptionOrNull()).isInstanceOf(IOException::class.java)
    }

    @Test fun malformedJsonThrows() = runBlocking<Unit> {
        server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest) = MockResponse().setBody("nope") }
        assertThat(runCatching { client.fetchPeriods(1.0, 2.0) }.isFailure).isTrue()
    }
}
