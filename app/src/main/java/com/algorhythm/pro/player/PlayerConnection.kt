package com.algorhythm.pro.player

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlayerConnection(context: Context) {

    data class QueuedItem(
        val mediaId: String,
        val title: String,
        val artist: String,
        val sourceUri: String,
        val artworkUrl: String?
    )

    private var controller: MediaController? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val pendingCommands = ArrayDeque<() -> Unit>()

    private val _playback = MutableStateFlow(PlaybackSnapshot())
    val playback: StateFlow<PlaybackSnapshot> = _playback.asStateFlow()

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
                controller?.addListener(playerListener)
                startTicker()
                while (pendingCommands.isNotEmpty()) {
                    pendingCommands.removeFirst().invoke()
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            publishSnapshot()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            publishSnapshot()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            publishSnapshot()
        }

        override fun onPlaybackParametersChanged(parameters: androidx.media3.common.PlaybackParameters) {
            publishSnapshot()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            publishSnapshot()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            publishSnapshot()
        }
    }

    fun playUrl(url: String, title: String, artist: String, artworkUrl: String?) {
        setQueue(listOf(QueuedItem(url, title, artist, url, artworkUrl)), 0)
    }

    fun setQueue(items: List<QueuedItem>, startIndex: Int) {
        withController {
            val mediaItems = items.map { it.toMediaItem() }
            val index = startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            it.setMediaItems(mediaItems, index, 0L)
            it.prepare()
            it.play()
        }
        publishSnapshot()
    }

    fun playQueue(items: List<QueuedItem>, startIndex: Int) = setQueue(items, startIndex)

    fun addToQueue(url: String, title: String, artist: String, artworkUrl: String?) {
        withController {
            it.addMediaItem(QueuedItem(url, title, artist, url, artworkUrl).toMediaItem())
        }
        publishSnapshot()
    }

    fun removeAt(index: Int) {
        withController {
            if (index in 0 until it.mediaItemCount) {
                it.removeMediaItem(index)
            }
        }
        publishSnapshot()
    }

    fun moveItem(from: Int, to: Int) {
        withController {
            if (from in 0 until it.mediaItemCount && to in 0 until it.mediaItemCount) {
                it.moveMediaItem(from, to)
            }
        }
        publishSnapshot()
    }

    fun playAt(index: Int) {
        withController {
            if (index in 0 until it.mediaItemCount) {
                it.seekTo(index, 0L)
                it.prepare()
                it.play()
            }
        }
        publishSnapshot()
    }

    fun pause() {
        withController { it.pause() }
    }

    fun resume() {
        withController { it.play() }
    }

    fun stop() {
        withController { it.stop() }
        publishSnapshot()
    }

    fun clearQueue() {
        withController {
            it.clearMediaItems()
        }
        publishSnapshot()
    }

    fun seekTo(positionMs: Long) {
        withController { it.seekTo(positionMs) }
    }

    fun seekBy(deltaMs: Long) {
        withController {
            val target = (it.currentPosition + deltaMs).coerceIn(0L, it.duration.coerceAtLeast(0L))
            it.seekTo(target)
        }
    }

    fun next() {
        withController {
            if (it.hasNextMediaItem()) it.seekToNextMediaItem()
        }
    }

    fun previous() {
        withController {
            if (it.hasPreviousMediaItem()) it.seekToPreviousMediaItem() else it.seekTo(0L)
        }
    }

    fun setSpeed(speed: Float) {
        withController {
            it.setPlaybackSpeed(speed.coerceIn(0.25f, 3.0f))
        }
    }

    fun setShuffle(enabled: Boolean) {
        withController { it.shuffleModeEnabled = enabled }
        publishSnapshot()
    }

    fun setRepeatMode(mode: Int) {
        withController {
            it.repeatMode = when (mode) {
                PlaybackSnapshot.REPEAT_ALL -> Player.REPEAT_MODE_ALL
                PlaybackSnapshot.REPEAT_ONE -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
        publishSnapshot()
    }

    fun queuedItems(): List<QueuedItem> {
        val activeController = controller ?: return emptyList()
        return (0 until activeController.mediaItemCount).map { index ->
            val item = activeController.getMediaItemAt(index)
            QueuedItem(
                mediaId = item.mediaId,
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                sourceUri = item.localConfiguration?.uri?.toString().orEmpty(),
                artworkUrl = item.mediaMetadata.artworkUri?.toString()
            )
        }
    }

    fun restoreQueue(items: List<QueuedItem>) {
        if (items.isEmpty()) return
        withController {
            it.setMediaItems(items.map { item -> item.toMediaItem() })
            it.prepare()
        }
        publishSnapshot()
    }

    val isPlaying: Boolean
        get() = controller?.isPlaying == true

    private fun withController(command: (MediaController) -> Unit) {
        val activeController = controller
        if (activeController == null) {
            pendingCommands.add { controller?.let(command) }
        } else {
            command(activeController)
        }
    }

    private fun QueuedItem.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(artworkUrl?.toUri())
            .build()
        return MediaItem.Builder()
            .setUri(sourceUri)
            .setMediaId(mediaId)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun publishSnapshot() {
        val activeController = controller ?: return
        val metadata = activeController.mediaMetadata
        val repeatMode = when (activeController.repeatMode) {
            Player.REPEAT_MODE_ALL -> PlaybackSnapshot.REPEAT_ALL
            Player.REPEAT_MODE_ONE -> PlaybackSnapshot.REPEAT_ONE
            else -> PlaybackSnapshot.REPEAT_OFF
        }
        _playback.value = PlaybackSnapshot(
            isPlaying = activeController.isPlaying,
            mediaId = activeController.currentMediaItem?.mediaId,
            title = metadata.title?.toString(),
            artist = metadata.artist?.toString(),
            artworkUrl = metadata.artworkUri?.toString(),
            positionMs = activeController.currentPosition.coerceAtLeast(0L),
            durationMs = activeController.duration.coerceAtLeast(0L),
            speed = activeController.playbackParameters.speed,
            shuffleEnabled = activeController.shuffleModeEnabled,
            repeatMode = repeatMode,
            queueSize = activeController.mediaItemCount,
            currentIndex = activeController.currentMediaItemIndex,
            hasQueue = activeController.mediaItemCount > 0
        )
    }

    private fun startTicker() {
        scope.launch {
            while (isActive) {
                if (controller?.isPlaying == true) {
                    val snapshot = _playback.value
                    if (snapshot.hasQueue) {
                        _playback.value = snapshot.copy(
                            positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L,
                            durationMs = controller?.duration?.coerceAtLeast(0L) ?: 0L
                        )
                    }
                }
                delay(500)
            }
        }
    }

    fun release() {
        scope.cancel()
        MediaController.releaseFuture(controllerFuture)
        controller = null
    }
}
