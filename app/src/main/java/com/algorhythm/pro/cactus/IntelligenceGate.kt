package com.algorhythm.pro.cactus

import android.content.Context
import com.algorhythm.pro.lowram.LowRamOptimizer

data class IntelligenceSupport(
    val abiSupported: Boolean,
    val weightsPresent: Boolean,
    val deviceCapable: Boolean,
    val featureEnabled: Boolean
) {
    val available: Boolean get() = abiSupported && weightsPresent && deviceCapable && featureEnabled
}

object IntelligenceGate {

    fun evaluate(
        abiSupported: Boolean,
        assetPaths: List<String>,
        deviceCapable: Boolean,
        featureEnabled: Boolean
    ): IntelligenceSupport = IntelligenceSupport(
        abiSupported = abiSupported,
        weightsPresent = assetPaths.isNotEmpty(),
        deviceCapable = deviceCapable,
        featureEnabled = featureEnabled
    )

    fun isDeviceCapable(context: Context, strategy: com.algorhythm.pro.lowram.ResourceStrategy? = null): Boolean {
        val resolved = strategy ?: LowRamOptimizer.getDeviceResourceStrategy(context)
        return resolved.allowBackgroundListening || totalRamBytes(context) >= LOW_RAM_FLOOR_BYTES
    }

    private fun totalRamBytes(context: Context): Long {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val memoryInfo = android.app.ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        return memoryInfo.totalMem
    }

    private const val LOW_RAM_FLOOR_BYTES = 2L * 1024 * 1024 * 1024
}
