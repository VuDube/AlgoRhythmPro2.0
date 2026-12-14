package com.algorhythm.pro.cactus

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AgentToolsTest {

    @Test
    fun `music tools json carries flat v4 schema`() {
        val json = AgentTools.buildToolsJson()
        val array = JSONArray(json)
        assertEquals(AgentTools.MUSIC_ACTIONS.size, array.length())
        val first = array.getJSONObject(0)
        assertTrue(first.has("name"))
        assertTrue(first.has("description"))
        assertTrue(first.has("parameters"))
        assertTrue(first.has("triggers"))
        assertEquals("object", first.getJSONObject("parameters").getString("type"))
    }

    @Test
    fun `play tools require a query argument`() {
        val array = JSONArray(AgentTools.buildToolsJson())
        val play = (0 until array.length())
            .map { array.getJSONObject(it) }
            .first { it.getString("name") == "play_music" }
        val parameters = play.getJSONObject("parameters")
        assertEquals("query", parameters.getJSONArray("required").getString(0))
        assertEquals(
            "string",
            parameters.getJSONObject("properties").getJSONObject("query").getString("type")
        )
    }

    @Test
    fun `parameterless tools carry empty required list`() {
        val array = JSONArray(AgentTools.buildToolsJson())
        val pause = (0 until array.length())
            .map { array.getJSONObject(it) }
            .first { it.getString("name") == "pause_playback" }
        assertEquals(0, pause.getJSONObject("parameters").getJSONArray("required").length())
    }

    @Test
    fun `extraction schema exposes tracks array and barcode`() {
        val schema = AgentTools.musicResolveSchema()
        val properties = schema.getJSONObject("properties")
        assertTrue(properties.has("artist"))
        assertTrue(properties.has("album"))
        assertTrue(properties.has("tracks"))
        assertTrue(properties.has("barcode"))
        assertEquals("array", properties.getJSONObject("tracks").getString("type"))
        val tools = JSONArray(
            AgentTools.buildExtractionToolsJson(schema, "resolve_music_query", "Resolves visual music cues")
        )
        assertEquals("resolve_music_query", tools.getJSONObject(0).getString("name"))
    }

    @Test
    fun `agent turn parsing extracts function calls and audio text`() {
        val payload = """
            {"type":"call","function_calls":[{"name":"play_music","arguments":{"query":"radiohead"}}],
             "audio_text":"Playing Radiohead"}
        """.trimIndent()
        val turn = CactusEngine.parseAgentTurn(payload)
        assertEquals(1, turn.actions.size)
        assertEquals("play_music", turn.actions[0].name)
        assertTrue(turn.actions[0].argumentsJson.contains("radiohead"))
        assertEquals("Playing Radiohead", turn.audioText)
    }

    @Test
    fun `agent turn parsing tolerates empty and string arguments`() {
        assertEquals(0, CactusEngine.parseAgentTurn("""{"type":"answer"}""").actions.size)
        val stringArgs = CactusEngine.parseAgentTurn(
            """{"function_calls":[{"name":"skip_track","arguments":"{}"}]}"""
        )
        assertEquals("{}", stringArgs.actions[0].argumentsJson)
    }

    @Test
    fun `transcript parsing maps word timestamps to milliseconds`() {
        val payload = """
            {"text":"play something calm","language":"en",
             "words":[{"word":"play","start":0.0,"end":0.4},{"word":"calm","start":0.8,"end":1.2}]}
        """.trimIndent()
        val transcript = CactusEngine.parseTranscript(payload)
        assertEquals("play something calm", transcript.text)
        assertEquals("en", transcript.language)
        assertEquals(2, transcript.words.size)
        assertEquals(800L, transcript.words[1].startMs)
        assertEquals(1200L, transcript.words[1].endMs)
    }

    @Test
    fun `audio conversion scales to unit range`() {
        val floats = AudioVectors.toFloatPcm(shortArrayOf(32767, -32768, 0))
        assertTrue(floats[0] > 0.99f && floats[0] <= 1.0f)
        assertTrue(floats[1] < -0.99f && floats[1] >= -1.0f)
        assertEquals(0f, floats[2], 1e-9f)
    }

    @Test
    fun `cosine similarity matches direction not magnitude`() {
        val a = floatArrayOf(1f, 0f, 1f)
        assertEquals(1.0, AudioVectors.cosine(a, a), 1e-9)
        assertEquals(1.0, AudioVectors.cosine(a, floatArrayOf(2f, 0f, 2f)), 1e-9)
        assertEquals(0.0, AudioVectors.cosine(a, floatArrayOf(0f, 1f, 0f)), 1e-9)
        assertEquals(0.0, AudioVectors.cosine(a, floatArrayOf(1f, 0f)), 1e-9)
        assertFalse(AudioVectors.cosine(a, floatArrayOf(-1f, 0f, -1f)) > 0)
    }

    @Test
    fun `sha256 verification accepts matching and rejects tampered bytes`() {
        val bytes = "algorhythm".toByteArray()
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = digest.joinToString("") { "%02x".format(it) }
        assertTrue(CactusEngine.verifySha256(bytes, hex))
        assertFalse(CactusEngine.verifySha256(bytes, hex.reversed()))
        assertFalse(CactusEngine.verifySha256("tampered".toByteArray(), hex))
    }
}
