package com.algorhythm.pro

import com.algorhythm.pro.network.LrcLibTrack
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LrcLibParsingTest {

    private val adapter = Moshi.Builder().build().adapter(LrcLibTrack::class.java)

    @Test
    fun `parses plain lyrics`() {
        val track = adapter.fromJson(
            """
            {
              "id": 1,
              "trackName": "Nightcall",
              "artistName": "Kavinsky",
              "plainLyrics": "Line one\nLine two",
              "syncedLyrics": null,
              "instrumental": false
            }
            """.trimIndent()
        )

        assertEquals("Line one\nLine two", track?.readableLyrics())
    }

    @Test
    fun `synced lyrics are stripped of timestamps when no plain lyrics exist`() {
        val track = adapter.fromJson(
            """
            {
              "plainLyrics": null,
              "syncedLyrics": "[00:12.50]First line\n[00:16.20]Second line\n[00:20.00]",
              "instrumental": false
            }
            """.trimIndent()
        )

        assertEquals("First line\nSecond line", track?.readableLyrics())
    }

    @Test
    fun `instrumental tracks get a marker`() {
        val track = adapter.fromJson("""{"instrumental": true}""")

        assertEquals(LrcLibTrack.INSTRUMENTAL_MARKER, track?.readableLyrics())
    }

    @Test
    fun `a track without any lyrics reads as unavailable`() {
        val track = adapter.fromJson("""{"instrumental": false}""")

        assertNull(track?.readableLyrics())
    }
}
