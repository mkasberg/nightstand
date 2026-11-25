package com.mkasberg.nightstand.weather

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class GeocodingClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: GeocodingClient
    private fun fixture(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()

    @Before fun setUp() {
        server = MockWebServer(); server.start()
        client = GeocodingClient(com.mkasberg.nightstand.testing.testHttpClient(), server.url("/"), server.url("/zip/"))
    }
    @After fun tearDown() { server.shutdown() }

    @Test fun normalizeStripsStateSuffix() {
        val n = GeocodingClient.Companion::normalizeQuery
        assertThat(n("Denver, CO")).isEqualTo("Denver")
        assertThat(n("Denver,CO")).isEqualTo("Denver")
        assertThat(n("Denver CO")).isEqualTo("Denver")
        assertThat(n("  denver , co  ")).isEqualTo("denver")
        assertThat(n("Salt Lake City, UT")).isEqualTo("Salt Lake City")
        assertThat(n("St. Louis MO")).isEqualTo("St. Louis")
        assertThat(n("Washington, DC")).isEqualTo("Washington")
    }

    @Test fun normalizeKeepsPlainNamesAndNonStateWords() {
        val n = GeocodingClient.Companion::normalizeQuery
        assertThat(n("Denver")).isEqualTo("Denver")
        assertThat(n("Los Angeles")).isEqualTo("Los Angeles")
        assertThat(n("Walla Walla")).isEqualTo("Walla Walla")
        assertThat(n("Rio de Janeiro")).isEqualTo("Rio de Janeiro")
        assertThat(n("CO")).isEqualTo("CO")
        assertThat(n("Bay XX")).isEqualTo("Bay XX")
    }

    @Test fun normalizeKeepsZipAsIs() {
        assertThat(GeocodingClient.normalizeQuery("80202")).isEqualTo("80202")
        assertThat(GeocodingClient.normalizeQuery(" 80202 ")).isEqualTo("80202")
    }

    @Test fun searchParsesResultsAndSendsExpectedRequest() = runBlocking<Unit> {
        server.enqueue(MockResponse().setBody(fixture("geocoding_denver.json")))
        val places = client.search("Denver, CO").getOrThrow()
        assertThat(places).hasSize(2)
        assertThat(places[0].name).isEqualTo("Denver")
        assertThat(places[0].state).isEqualTo("Colorado")
        assertThat(places[0].lat).isWithin(1e-4).of(39.73915)
        assertThat(places[0].lon).isWithin(1e-4).of(-104.9847)
        assertThat(places[0].postcodes).containsAtLeast("80201", "80202")
        assertThat(places[1].state).isEqualTo("Pennsylvania")
        val req = server.takeRequest()
        assertThat(req.requestUrl!!.encodedPath).isEqualTo("/v1/search")
        assertThat(req.requestUrl!!.queryParameter("name")).isEqualTo("Denver")
        assertThat(req.requestUrl!!.queryParameter("countryCode")).isEqualTo("US")
        assertThat(req.requestUrl!!.queryParameter("count")).isEqualTo("10")
        assertThat(req.requestUrl!!.queryParameter("language")).isEqualTo("en")
        assertThat(req.requestUrl!!.queryParameter("format")).isEqualTo("json")
        assertThat(places[0].toLocation().displayName).isEqualTo("Denver, Colorado")
    }

    @Test fun zipIsLookedUpWithZippopotam() = runBlocking<Unit> {
        server.enqueue(
            MockResponse().setBody(
                """{"country": "United States", "post code": "80130", "places": [{"place name": "Littleton",
                   "longitude": "-104.9218", "latitude": "39.5414", "state": "Colorado", "state abbreviation": "CO"}]}""",
            ),
        )
        val p = client.search(" 80130 ").getOrThrow().single()
        assertThat(server.takeRequest().requestUrl!!.encodedPath).isEqualTo("/zip/us/80130")
        assertThat(p.name).isEqualTo("Littleton")
        assertThat(p.state).isEqualTo("Colorado")
        assertThat(p.lat).isWithin(1e-4).of(39.5414)
        assertThat(p.lon).isWithin(1e-4).of(-104.9218)
        assertThat(p.postcodes).containsExactly("80130")
    }

    @Test fun unknownZipIsEmpty() = runBlocking<Unit> {
        server.enqueue(MockResponse().setResponseCode(404).setBody("{}"))
        assertThat(client.search("00000").getOrThrow()).isEmpty()
    }

    @Test fun zipServerErrorIsFailure() = runBlocking<Unit> {
        server.enqueue(MockResponse().setResponseCode(500))
        assertThat(client.search("80130").isFailure).isTrue()
    }

    @Test fun missingResultsKeyMeansEmpty() = runBlocking<Unit> {
        server.enqueue(MockResponse().setBody("""{"generationtime_ms":0.5}"""))
        assertThat(client.search("Nowhereville").getOrThrow()).isEmpty()
    }

    @Test fun missingAdminAndPostcodesAreTolerated() = runBlocking<Unit> {
        server.enqueue(MockResponse().setBody("""{"results":[{"name":"X","latitude":1.0,"longitude":2.0}]}"""))
        val p = client.search("X").getOrThrow().single()
        assertThat(p.state).isNull(); assertThat(p.postcodes).isEmpty()
    }

    @Test fun blankQueryMakesNoRequest() = runBlocking<Unit> {
        assertThat(client.search("   ").getOrThrow()).isEmpty()
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test fun httpErrorIsFailure() = runBlocking<Unit> {
        server.enqueue(MockResponse().setResponseCode(500))
        assertThat(client.search("Denver").isFailure).isTrue()
    }

    @Test fun malformedJsonIsFailure() = runBlocking<Unit> {
        server.enqueue(MockResponse().setBody("<html>oops"))
        assertThat(client.search("Denver").isFailure).isTrue()
    }

    @Test fun timeoutIsFailure() = runBlocking<Unit> {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertThat(client.search("Denver").isFailure).isTrue()
    }

    @Test fun connectionRefusedIsFailure() = runBlocking<Unit> {
        server.shutdown()
        assertThat(client.search("Denver").isFailure).isTrue()
    }
}
