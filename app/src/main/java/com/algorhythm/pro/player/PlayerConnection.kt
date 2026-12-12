package com.algorhythm.pro.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors

class PlayerConnection(context: Context) {

    private var controller: MediaController? = null

    private val controllerFuture = MediaController.Builder(
        context,
        SessionToken(context, ComponentName(context, PlaybackService::class.java))
    ).buildAsync()

    init {
        controllerFuture.addListener(
            {
                controller = try {
                    controllerFuture.get()
                } catch (e: Exception) {
                    Log.w("AlgoRhythm_Player", "Media controller unavailable: ${e.message}")
                    null
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    fun playUrl(url: String, title: String, artist: String, artworkUrl: String?) {
        val activeController = controller ?: return
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(artworkUrl?.let { Uri.parse(it) })
            .build()
        val item = MediaItem.Builder()
            .setUri(url)
            .setMediaMetadata(metadata)
            .build()
        activeController.setMediaItem(item)
        activeController.prepare()
        activeController.play()
    }

    fun pause() {
        controller?.pause()
    }

    fun resume() {
        controller?.play()
    }

    fun stop() {
        controller?.stop()
    }

    val isPlaying: Boolean
        get() = controller?.isPlaying == true

    fun release() {
        MediaController.releaseFuture(controllerFuture)
        controller = null
    }
}
