package com.example.lowram

import android.content.Context
import android.app.ActivityManager
import android.util.Log

object LowRamOptimizer {
    private const val TAG = "AlgoRhythm_Optimizer"

    fun getDeviceResourceStrategy(context: Context): ResourceStrategy {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val isLowRam = am.isLowRamDevice
        val totalMemory = Runtime.getRuntime().totalMemory() / (1024 * 1024)

        Log.d(TAG, "Runtime Memory Check: Low_RAM=$isLowRam, AppHeapSize=${totalMemory}MB")

        return if (isLowRam || totalMemory < 128) {
            ResourceStrategy(
                halkAlgoEnabled = true, // Use lower resource Haitsma-Kalker
                canvasStepSize = 16,     // Coarser rendering cycles
                enableTFLiteInference = false,
                audioCacheLimitBytes = 16 * 1024 * 1024 // 16MB Cache capped
            )
        } else {
            ResourceStrategy(
                halkAlgoEnabled = false, // Use high-fidelity Wang/Panako
                canvasStepSize = 8,      // High fidelity waveform rendering
                enableTFLiteInference = true,
                audioCacheLimitBytes = 128 * 1024 * 1024 // 128MB Cache capped
            )
        }
    }
}

data class ResourceStrategy(
    val halkAlgoEnabled: Boolean,
    val canvasStepSize: Int,
    val enableTFLiteInference: Boolean,
    val audioCacheLimitBytes: Long
)
