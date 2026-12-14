package com.algorhythm.pro.recognition

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.algorhythm.pro.MainActivity
import com.algorhythm.pro.R
import com.algorhythm.pro.data.DiscoveryRepository
import com.algorhythm.pro.data.RemoteConfig
import com.algorhythm.pro.identification.IdentificationResult
import com.algorhythm.pro.identification.IdentificationRepository
import com.algorhythm.pro.model.UserDiscovery
import com.algorhythm.pro.network.ITunesDefaultClient
import com.algorhythm.pro.network.ITunesTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class RecognitionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val liveEngine by lazy {
        LiveRecognitionEngine(
            context = this,
            remoteConfig = RemoteConfig(applicationContext)
        )
    }
    private val discoveryRepository = DiscoveryRepository()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()
        scope.launch {
            try {
                runIdentificationCycle()
            } finally {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runIdentificationCycle() {
        when (val result = liveEngine.recognize()) {
            is LiveResult.Match -> {
                val enrichment = enrichWithPreview(result.track.title, result.track.artist)
                val narrative = com.algorhythm.pro.data.synthesizeRhythmFlow(
                    enrichment?.primaryGenreName.orEmpty(),
                    "Identified from ambient audio",
                    result.track.title,
                    result.track.artist
                )
                val discovery = UserDiscovery(
                    trackId = result.track.trackKey ?: "track_${System.currentTimeMillis()}",
                    title = result.track.title,
                    artist = result.track.artist,
                    album = "",
                    genre = enrichment?.primaryGenreName.orEmpty(),
                    confidence = 1f,
                    narrativeFlow = narrative,
                    streamUrl = enrichment?.previewUrl,
                    artworkUrl = enrichment?.artworkUrlLarge ?: result.track.artworkUrl,
                    mbid = null,
                    acoustid = null,
                    identifiedAt = System.currentTimeMillis()
                )
                discoveryRepository.insert(discovery)
                notifyResult(
                    getString(R.string.notif_found_song, result.track.title, result.track.artist),
                    discovery
                )
            }

            is LiveResult.LocalMatch -> {
                val narrative = com.algorhythm.pro.data.synthesizeRhythmFlow(
                    "",
                    getString(R.string.local_match_source),
                    result.match.title,
                    result.match.artist
                )
                val discovery = UserDiscovery(
                    trackId = result.match.trackId,
                    title = result.match.title,
                    artist = result.match.artist,
                    confidence = result.match.score,
                    narrativeFlow = narrative,
                    identifiedAt = System.currentTimeMillis()
                )
                discoveryRepository.insert(discovery)
                notifyResult(
                    getString(R.string.notif_found_song, result.match.title, result.match.artist),
                    discovery
                )
            }

            LiveResult.NoMatch ->
                notifyResult(getString(R.string.notif_no_match_found), null)

            is LiveResult.Failure ->
                notifyResult(
                    when (result.reason) {
                        LiveResult.Reason.NO_AUDIO ->
                            getString(R.string.notif_no_music_heard)
                        LiveResult.Reason.DISABLED ->
                            getString(R.string.notif_recognition_paused)
                        LiveResult.Reason.RATE_LIMITED ->
                            getString(R.string.notif_service_busy)
                        LiveResult.Reason.NETWORK_ERROR ->
                            getString(R.string.notif_recognition_unavailable)
                    },
                    null
                )
        }
    }

    private suspend fun enrichWithPreview(title: String, artist: String): ITunesTrack? = try {
        ITunesDefaultClient.service.searchTrack("$artist $title", limit = 1)
            .results.firstOrNull()
    } catch (e: Exception) {
        null
    }

    private fun notifyResult(text: String, discovery: UserDiscovery?) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_listening)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
        manager.notify(NOTIFICATION_ID_RESULT, builder.build())
    }

    private fun startForegroundCompat() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_listening)
            .setContentTitle(getString(R.string.notif_listening_title))
            .setContentText(getString(R.string.notif_listening_text))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID_FOREGROUND,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID_FOREGROUND, notification)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "algorhythm_recognition"
        private const val NOTIFICATION_ID_FOREGROUND = 41
        private const val NOTIFICATION_ID_RESULT = 42

        fun start(context: Context) {
            val intent = Intent(context, RecognitionService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
