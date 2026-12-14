package com.algorhythm.pro.cactus

import org.json.JSONArray
import org.json.JSONObject

data class MusicAction(val name: String, val description: String)

object AgentTools {

    val MUSIC_ACTIONS = listOf(
        MusicAction(
            "play_music",
            "Starts playback. Use for play requests with an optional song, artist, album or mood."
        ),
        MusicAction(
            "pause_playback",
            "Pauses the currently playing audio."
        ),
        MusicAction(
            "skip_track",
            "Skips to the next track."
        ),
        MusicAction(
            "previous_track",
            "Goes back to the previous track."
        ),
        MusicAction(
            "search_music",
            "Searches for a song, artist or album by name and returns matches."
        ),
        MusicAction(
            "identify_song",
            "Identifies the song currently playing near the microphone."
        )
    )

    fun buildToolsJson(actions: List<MusicAction> = MUSIC_ACTIONS): String {
        val array = JSONArray()
        for (action in actions) {
            val properties = JSONObject()
            val required = JSONArray()
            when (action.name) {
                "play_music", "search_music" -> {
                    properties.put(
                        "query",
                        JSONObject()
                            .put("type", "string")
                            .put("description", "Song, artist, album or mood to play or search for")
                    )
                    required.put("query")
                }
            }
            array.put(
                JSONObject()
                    .put("name", action.name)
                    .put("description", action.description)
                    .put(
                        "parameters",
                        JSONObject()
                            .put("type", "object")
                            .put("properties", properties)
                            .put("required", required)
                    )
                    .put("triggers", JSONArray().put(action.name.replace('_', ' ')))
            )
        }
        return array.toString()
    }

    fun buildExtractionToolsJson(schema: JSONObject, toolName: String, description: String): String {
        val array = JSONArray()
        array.put(
            JSONObject()
                .put("name", toolName)
                .put("description", description)
                .put("parameters", schema)
                .put("triggers", JSONArray().put(toolName.replace('_', ' ')))
        )
        return array.toString()
    }

    fun musicResolveSchema(): JSONObject {
        val schema = JSONObject()
            .put("type", "object")
        val properties = JSONObject()
        properties.put(
            "artist",
            JSONObject().put("type", "string").put("description", "Artist name if visible")
        )
        properties.put(
            "album",
            JSONObject().put("type", "string").put("description", "Album title if visible")
        )
        properties.put(
            "tracks",
            JSONObject()
                .put("type", "array")
                .put("items", JSONObject().put("type", "string"))
                .put("description", "Track titles if visible")
        )
        properties.put(
            "barcode",
            JSONObject().put("type", "string").put("description", "Decoded product barcode digits")
        )
        schema.put("properties", properties)
        schema.put("required", JSONArray().put("tracks"))
        return schema
    }
}
