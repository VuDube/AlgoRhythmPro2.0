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
import com.algorhythm.pro.fingerprint.AudioFpJni
import com.algorhythm.pro.identification.IdentificationRepository
import com.algorhythm.pro.identification.IdentificationResult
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
    private val captureEngine = AudioCaptureEngine()
    private val identificationRepository = IdentificationRepository()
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
        val capture = captureEngine.capture(
            context = this,
            durationSeconds = 10
        )
        if (capture.pcm.isEmpty()) {
            notifyResult(getString(R.string.notif_no_music_heard), null)
            return
        }
        if (!AudioFpJni.isLibraryLoaded) {
            notifyResult(getString(R.string.notif_engine_unavailable), null)
            return
        }
        val fingerprint = AudioFpJni.computeFingerprint(capture.pcm, capture.sampleRate)
        if (fingerprint.isNullOrBlank()) {
            notifyResult(getString(R.string.notif_clip_too_short), null)
            return
        }

        when (val result = identificationRepository.identify(fingerprint, capture.durationSeconds)) {
            is IdentificationResult.Match -> {
                val enrichment = enrichWithPreview(result.track.title, result.track.artist)
                val narrative = com.algorhythm.pro.data.synthesizeRhythmFlow(
                    result.track.genre,
                    "Identified from ambient audio",
                    result.track.title,
                    result.track.artist
                )
                val discovery = UserDiscovery(
                    trackId = result.track.mbid ?: "track_${System.currentTimeMillis()}",
                    title = result.track.title,
                    artist = result.track.artist,
                    album = result.track.album,
                    genre = result.track.genre,
                    confidence = result.track.score,
                    narrativeFlow = narrative,
                    streamUrl = enrichment?.previewUrl,
                    artworkUrl = enrichment?.artworkUrlLarge,
                    mbid = result.track.mbid,
                    acoustid = result.track.acoustid,
                    identifiedAt = System.currentTimeMillis()
                )
                discoveryRepository.insert(discovery)
                notifyResult(
                    getString(R.string.notif_found_song, result.track.title, result.track.artist),
                    discovery
                )
            }

            IdentificationResult.NoMatch ->
                notifyResult(getString(R.string.notif_no_match_found), null)

            is IdentificationResult.Failure ->
                notifyResult(
                    when (result.reason) {
                        IdentificationResult.Reason.MISSING_API_KEY ->
                            getString(R.string.notif_service_key_missing)
                        else -> getString(R.string.notif_recognition_unavailable)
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
