package com.algorhythm.pro.player

data class PlaybackSnapshot(
    val isPlaying: Boolean = false,
    val mediaId: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val artworkUrl: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = REPEAT_OFF,
    val queueSize: Int = 0,
    val currentIndex: Int = -1,
    val hasQueue: Boolean = false
) {
    companion object {
        const val REPEAT_OFF = 0
        const val REPEAT_ALL = 1
        const val REPEAT_ONE = 2
    }
}
