package com.example.player

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

class ExoPlayerManager(private val context: Context) {
    private val TAG = "AlgoRhythm_Player"
    private var exoPlayer: ExoPlayer? = null
    private var fallbackPlayer: MediaPlayer? = null
    private var isUsingFallback = false

    init {
        try {
            exoPlayer = ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_OFF
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        Log.d(TAG, "ExoPlayer status dynamic changed: $playbackState")
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "ExoPlayer playback failed: ${error.message}. Switching to MediaPlayer fallback.")
                        isUsingFallback = true
                    }
                })
            }
        } catch (e: Exception) {
            Log.w(TAG, "ExoPlayer could not be initialized: ${e.message}. Launching standard system MediaPlayer.")
            isUsingFallback = true
        }
    }

    fun play(filePath: String) {
        stop()
        if (!isUsingFallback && exoPlayer != null) {
            try {
                val mediaItem = MediaItem.fromUri(Uri.fromFile(File(filePath)))
                exoPlayer?.setMediaItem(mediaItem)
                exoPlayer?.prepare()
                exoPlayer?.play()
                Log.i(TAG, "Playing via ExoPlayer: $filePath")
                return
            } catch (e: Exception) {
                Log.e(TAG, "ExoPlayer init play error: ${e.message}. Routing to MediaPlayer fallback.")
                isUsingFallback = true
            }
        }

        // Standard Android MediaPlayer Fallback
        try {
            fallbackPlayer = MediaPlayer().apply {
                setDataSource(filePath)
                prepare()
                start()
            }
            Log.i(TAG, "Playing via MediaPlayer: $filePath")
        } catch (e: Exception) {
            Log.e(TAG, "MediaPlayer playback error: ${e.message}")
        }
    }

    fun playUrl(url: String) {
        stop()
        if (!isUsingFallback && exoPlayer != null) {
            try {
                val mediaItem = MediaItem.fromUri(Uri.parse(url))
                exoPlayer?.setMediaItem(mediaItem)
                exoPlayer?.prepare()
                exoPlayer?.play()
                Log.i(TAG, "Playing URL via ExoPlayer: $url")
                return
            } catch (e: Exception) {
                Log.e(TAG, "ExoPlayer URL playback failed. Accessing MediaPlayer fallback.")
                isUsingFallback = true
            }
        }

        try {
            fallbackPlayer = MediaPlayer().apply {
                setDataSource(url)
                prepare()
                start()
            }
            Log.i(TAG, "Playing URL via MediaPlayer: $url")
        } catch (e: Exception) {
            Log.e(TAG, "MediaPlayer URL resource error: ${e.message}")
        }
    }

    fun pause() {
        if (!isUsingFallback && exoPlayer != null) {
            exoPlayer?.pause()
        } else {
            fallbackPlayer?.let {
                if (it.isPlaying) {
                    it.pause()
                }
            }
        }
    }

    fun resume() {
        if (!isUsingFallback && exoPlayer != null) {
            exoPlayer?.play()
        } else {
            fallbackPlayer?.start()
        }
    }

    fun stop() {
        if (exoPlayer != null) {
            exoPlayer?.stop()
        }
        fallbackPlayer?.let {
            try {
                if (it.isPlaying) {
                     it.stop()
                }
                it.reset()
                it.release()
            } catch (e: Exception) {
                // Ignore player errors
            }
        }
        fallbackPlayer = null
    }

    fun release() {
        stop()
        exoPlayer?.release()
        exoPlayer = null
    }
}
