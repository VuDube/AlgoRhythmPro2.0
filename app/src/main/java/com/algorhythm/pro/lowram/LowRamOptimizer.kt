package com.algorhythm.pro.lowram

import android.app.ActivityManager
import android.content.Context

data class ResourceStrategy(
    val captureDurationSeconds: Int,
    val waveformStepSize: Int,
    val allowBackgroundListening: Boolean,
    val audioCacheLimitBytes: Long
)

object LowRamOptimizer {

    fun getDeviceResourceStrategy(context: Context): ResourceStrategy {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
        val isLowRam = activityManager.isLowRamDevice

        return if (isLowRam || memoryInfo.totalMem < 2L * 1024 * 1024 * 1024) {
            ResourceStrategy(
                captureDurationSeconds = 8,
                waveformStepSize = 16,
                allowBackgroundListening = false,
                audioCacheLimitBytes = 16L * 1024 * 1024
            )
        } else {
            ResourceStrategy(
                captureDurationSeconds = 12,
                waveformStepSize = 8,
                allowBackgroundListening = true,
                audioCacheLimitBytes = 128L * 1024 * 1024
            )
        }
    }
}
