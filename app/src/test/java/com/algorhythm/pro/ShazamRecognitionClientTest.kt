package com.algorhythm.pro

import com.algorhythm.pro.network.ShazamRecognitionClient
import com.algorhythm.pro.network.ShazamUnavailableException
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ShazamRecognitionClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: ShazamRecognitionClient

    private val trackJson = """
        {
          "matches": [{"id": "m1", "offset": 12}],
          "track": {
            "key": "tkey1",
            "title": "Nightcall",
            "subtitle": "Kavinsky • OutRun",
            "url": "https://www.shazam.com/track/1",
            "share": {"image": "https://img/share.jpg"},
            "images": {"coverart": "https://img/small.jpg", "coverart_hq": "https://img/hq.jpg"}
          }
        }
    """.trimIndent()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = ShazamRecognitionClient(baseUrl = server.url("/discovery/v5/%s/%s/android/-/tag/%s/%s?sync=true").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `parses a matched track response`() {
        server.enqueue(MockResponse().setBody(trackJson))

        val result = client.lookup("data:audio/vnd.shazam.sig;base64,QUJD", 3000)

        assertEquals("Nightcall", result?.title)
        assertEquals("Kavinsky", result?.artist)
        assertEquals("tkey1", result?.trackKey)
        assertEquals("https://img/hq.jpg", result?.artworkUrl)
    }

    @Test
    fun `a response without a track is reported as no match`() {
        server.enqueue(MockResponse().setBody("""{"matches": [], "track": null}"""))

        val result = client.lookup("data:audio/vnd.shazam.sig;base64,QUJD", 3000)

        assertNull(result)
    }

    @Test
    fun `the request posts the signature payload in the documented shape`() {
        server.enqueue(MockResponse().setBody(trackJson))

        client.lookup("data:audio/vnd.shazam.sig;base64,QUJD", 3000)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertTrue(recorded.path!!.contains("/discovery/v5/en/"))
        assertTrue(recorded.getHeader("X-Shazam-Platform") == "IPHONE")
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"signature\":{\"uri\":\"data:audio/vnd.shazam.sig;base64,QUJD\",\"samplems\":3000}"))
        assertTrue(body.contains("\"timestamp\":"))
        assertTrue(body.contains("\"context\":{}"))
    }

    @Test
    fun `a rate limit surfaces as a retryable unavailability`() {
        server.enqueue(
            MockResponse().setResponseCode(429).setHeader("Retry-After", "2").setBody("{}")
        )

        var thrown: ShazamUnavailableException? = null
        try {
            client.lookup("data:audio/vnd.shazam.sig;base64,QUJD", 3000)
        } catch (e: ShazamUnavailableException) {
            thrown = e
        }

        assertTrue(thrown != null)
        assertEquals(2L, thrown?.retryAfterSeconds)
    }

    @Test
    fun `a server error surfaces as unavailability`() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("{}"))

        var thrown: ShazamUnavailableException? = null
        try {
            client.lookup("data:audio/vnd.shazam.sig;base64,QUJD", 3000)
        } catch (e: ShazamUnavailableException) {
            thrown = e
        }

        assertTrue(thrown != null)
        assertNull(thrown?.retryAfterSeconds)
    }
}
