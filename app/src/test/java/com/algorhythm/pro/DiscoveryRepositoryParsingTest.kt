package com.algorhythm.pro

import com.algorhythm.pro.data.DiscoveryRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryRepositoryParsingTest {

    private val repository = DiscoveryRepository()

    @Test
    fun `parses clean json array`() {
        val json = """
            [
              {"title":"Nightcall","artist":"Kavinsky","genre":"Synthwave","narrative":"Drives the mood."},
              {"title":"Midnight City","artist":"M83","genre":"Dream Pop","narrative":"Lifts the night."}
            ]
        """.trimIndent()

        val parsed = repository.parseRecommendations(json)

        assertEquals(2, parsed.size)
        assertEquals("Nightcall", parsed[0].title)
        assertEquals("Kavinsky", parsed[0].artist)
        assertEquals("Synthwave", parsed[0].genre)
        assertEquals("Drives the mood.", parsed[0].narrativeFlow)
    }

    @Test
    fun `strips markdown code fences`() {
        val json = "```json\n[{\"title\":\"Intro\",\"artist\":\"The xx\",\"genre\":\"Indie\",\"narrative\":\"Calm.\"}]\n```"
        val parsed = repository.parseRecommendations(json)
        assertEquals(1, parsed.size)
        assertEquals("Intro", parsed[0].title)
    }

    @Test
    fun `strips leading chatter before array`() {
        val json = "Here are your songs:\n[{\"title\":\"Teardrop\",\"artist\":\"Massive Attack\",\"genre\":\"Trip Hop\",\"narrative\":\"Slow burn.\"}]"
        val parsed = repository.parseRecommendations(json)
        assertEquals(1, parsed.size)
        assertEquals("Teardrop", parsed[0].title)
    }

    @Test
    fun `returns empty list for malformed json`() {
        assertTrue(repository.parseRecommendations("not json at all").isEmpty())
    }

    @Test
    fun `returns empty list for missing fields`() {
        assertTrue(repository.parseRecommendations("[{\"artist\":\"Only\"}]").isEmpty())
    }
}
