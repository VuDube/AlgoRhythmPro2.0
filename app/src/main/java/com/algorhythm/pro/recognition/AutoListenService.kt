package com.algorhythm.pro.recognition

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.algorhythm.pro.AlgoApplication
import com.algorhythm.pro.MainActivity
import com.algorhythm.pro.R
import com.algorhythm.pro.cactus.CactusEngine
import com.algorhythm.pro.cactus.WhistleFallbackEngine
import com.algorhythm.pro.data.DiscoveryRepository
import com.algorhythm.pro.data.RemoteConfig
import com.algorhythm.pro.data.synthesizeRhythmFlow
import com.algorhythm.pro.lowram.LowRamOptimizer
import com.algorhythm.pro.model.UserDiscovery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AutoListenService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val discoveryRepository = DiscoveryRepository()
    private val remoteConfig by lazy { RemoteConfig(applicationContext) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundCompat()
        scope.launch {
            try {
                runAmbientLoop()
            } finally {
                stopSelf()
            }
        }
        return START_STICKY
    }

    private suspend fun runAmbientLoop() {
        val captureEngine = AudioCaptureEngine()
        val fallbackEngine = WhistleFallbackEngine(
            dao = AlgoApplication.instance.database.clipEmbeddingDao()
        ) { pcm ->
            CactusEngine.getInstance(applicationContext).embedAudio(pcm)
        }
        while (currentCoroutineContext().isActive) {
            delay(CHECK_INTERVAL_MS)
            if (!shouldListen()) continue
            val capture = captureEngine.capture(
                context = this,
                durationSeconds = CAPTURE_SECONDS,
                sampleRate = SAMPLE_RATE_HZ
            )
            if (capture.pcm.size < SAMPLE_RATE_HZ * WhistleFallbackEngine.MIN_CLIP_SECONDS) continue
            val match = try {
                fallbackEngine.match(capture.pcm, SAMPLE_RATE_HZ)
            } catch (e: Exception) {
                null
            } ?: continue

            val narrative = synthesizeRhythmFlow(
                "",
                getString(R.string.local_match_source),
                match.title,
                match.artist
            )
            val discovery = UserDiscovery(
                trackId = match.trackId,
                title = match.title,
                artist = match.artist,
                confidence = match.score,
                narrativeFlow = narrative,
                identifiedAt = System.currentTimeMillis()
            )
            discoveryRepository.insert(discovery)
            notifyResult(
                getString(R.string.notif_found_song, match.title, match.artist),
                discovery
            )
        }
    }

    private fun shouldListen(): Boolean {
        if (!LowRamOptimizer.getDeviceResourceStrategy(this).allowBackgroundListening) {
            return false
        }
        if (!remoteConfig.currentPolicy().ambientEnabled) {
            return false
        }
        return batteryHealthy()
    }

    private fun batteryHealthy(): Boolean {
        val manager = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val status = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            return charging || level >= MIN_BATTERY_PERCENT
        }
        return level >= MIN_BATTERY_PERCENT
    }

    private fun notifyResult(text: String, discovery: UserDiscovery) {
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
            .setStyle(NotificationCompat.BigTextStyle().bigText(discovery.narrativeFlow))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
        try {
            manager.notify(NOTIFICATION_ID_RESULT, builder.build())
        } catch (e: SecurityException) {
        }
    }

    private fun startForegroundCompat() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW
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
            .setContentTitle(getString(R.string.auto_listen_notification_title))
            .setContentText(getString(R.string.auto_listen_notification_text))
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
        private const val CHANNEL_ID = "algorhythm_auto_listen"
        private const val NOTIFICATION_ID_FOREGROUND = 51
        private const val NOTIFICATION_ID_RESULT = 52
        private const val CHECK_INTERVAL_MS = 4L * 60 * 1000
        private const val CAPTURE_SECONDS = 4
        private const val SAMPLE_RATE_HZ = 16000
        private const val MIN_BATTERY_PERCENT = 20
        const val ACTION_STOP = "com.algorhythm.pro.action.STOP_AUTO_LISTEN"

        fun start(context: Context) {
            val intent = Intent(context, AutoListenService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AutoListenService::class.java))
        }
    }
}
