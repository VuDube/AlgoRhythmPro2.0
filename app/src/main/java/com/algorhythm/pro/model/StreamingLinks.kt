package com.algorhythm.pro.model

import java.net.URLEncoder

data class StreamingLink(
    val label: String,
    val url: String
)

object StreamingLinks {

    fun forTrack(artist: String, title: String): List<StreamingLink> {
        val query = urlEncode("$artist $title")
        return listOf(
            StreamingLink(LABEL_APPLE_MUSIC, "https://music.apple.com/us/search?term=$query"),
            StreamingLink(LABEL_SPOTIFY, "https://open.spotify.com/search/$query"),
            StreamingLink(LABEL_YOUTUBE, "https://music.youtube.com/search?q=$query")
        )
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    const val LABEL_APPLE_MUSIC = "Apple Music"
    const val LABEL_SPOTIFY = "Spotify"
    const val LABEL_YOUTUBE = "YouTube"
}
