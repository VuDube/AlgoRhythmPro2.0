package com.algorhythm.pro

import com.algorhythm.pro.identification.AcoustIdLookupResponse
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AcoustIdResponseParsingTest {

    private val adapter = Moshi.Builder().build().adapter(AcoustIdLookupResponse::class.java)

    @Test
    fun `parses successful lookup with recordings`() {
        val json = """
            {
              "status": "ok",
              "results": [
                {
                  "id": "acoustid-1",
                  "score": 0.94,
                  "duration": 241,
                  "recordings": [
                    {
                      "id": "mbid-123",
                      "title": "Nightcall",
                      "duration": 241,
                      "artists": [
                        {"id": "a1", "name": "Kavinsky", "joinphrase": " feat. "}
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val response = adapter.fromJson(json)

        assertEquals("ok", response?.status)
        assertEquals(1, response?.results?.size)
        val result = response?.results?.first()
        assertEquals("acoustid-1", result?.id)
        assertEquals(0.94, result?.score ?: 0.0, 0.0001)
        assertEquals("Nightcall", result?.recordings?.first()?.title)
        assertEquals("Kavinsky", result?.recordings?.first()?.artists?.first()?.name)
        assertEquals(" feat. ", result?.recordings?.first()?.artists?.first()?.joinphrase)
    }

    @Test
    fun `parses error response`() {
        val json = """{"status":"error","error":{"code":6,"message":"fingerprint"}}"""
        val response = adapter.fromJson(json)
        assertEquals("error", response?.status)
        assertEquals(6, response?.error?.code)
        assertTrue(response?.results?.isEmpty() == true)
    }

    @Test
    fun `parses empty results`() {
        val response = adapter.fromJson("""{"status":"ok","results":[]}""")
        assertTrue(response?.results?.isEmpty() == true)
    }
}
