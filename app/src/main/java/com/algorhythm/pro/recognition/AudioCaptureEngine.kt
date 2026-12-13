package com.algorhythm.pro.recognition

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

data class CaptureResult(
    val pcm: ShortArray,
    val sampleRate: Int,
    val durationSeconds: Int,
    val permissionDenied: Boolean = false,
    val microphoneUnavailable: Boolean = false
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

class AudioCaptureEngine {

    suspend fun capture(
        context: Context,
        durationSeconds: Int,
        sampleRate: Int = 44100,
        onAmplitude: (Float) -> Unit = {}
    ): CaptureResult = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext CaptureResult(
                pcm = ShortArray(0),
                sampleRate = sampleRate,
                durationSeconds = 0,
                permissionDenied = true
            )
        }

        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBufferSize <= 0) {
            Log.w(TAG, "Invalid capture buffer size: $minBufferSize")
            return@withContext CaptureResult(ShortArray(0), sampleRate, 0, microphoneUnavailable = true)
        }

        var audioRecord: AudioRecord? = null
        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                minBufferSize * 2
            )
            if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                return@withContext CaptureResult(ShortArray(0), sampleRate, 0, microphoneUnavailable = true)
            }

            val chunks = ArrayList<ShortArray>()
            var totalSamples = 0L
            val targetSamples = sampleRate.toLong() * durationSeconds
            val buffer = ShortArray(sampleRate / 10)
            audioRecord.startRecording()

            while (totalSamples < targetSamples && currentCoroutineContext().isActive) {
                val read = audioRecord.read(buffer, 0, buffer.size)
                if (read > 0) {
                    chunks.add(buffer.copyOf(read))
                    totalSamples += read
                    var sum = 0.0
                    for (i in 0 until read) {
                        sum += buffer[i] * buffer[i]
                    }
                    onAmplitude((Math.sqrt(sum / read) / 32768.0).toFloat().coerceIn(0f, 1f))
                } else if (read < 0) {
                    break
                }
            }

            audioRecord.stop()
            val pcm = ShortArray(totalSamples.toInt())
            var offset = 0
            for (chunk in chunks) {
                chunk.copyInto(pcm, offset)
                offset += chunk.size
            }
            CaptureResult(
                pcm = pcm,
                sampleRate = sampleRate,
                durationSeconds = (totalSamples / sampleRate).toInt()
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Capture permission revoked mid-flight: ${e.message}")
            CaptureResult(ShortArray(0), sampleRate, 0, permissionDenied = true)
        } catch (e: Exception) {
            Log.e(TAG, "Capture failed: ${e.message}")
            CaptureResult(ShortArray(0), sampleRate, 0, microphoneUnavailable = true)
        } finally {
            try {
                audioRecord?.release()
            } catch (e: Exception) {
                Log.w(TAG, "AudioRecord release failed: ${e.message}")
            }
        }
    }

    suspend fun captureStreaming(
        context: Context,
        sampleRate: Int = 16000,
        maxDurationSeconds: Int = 12,
        windowSeconds: Int = 3,
        onWindow: (pcm: ShortArray, seconds: Int) -> Boolean,
        onAmplitude: (Float) -> Unit = {}
    ): CaptureResult = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext CaptureResult(
                pcm = ShortArray(0),
                sampleRate = sampleRate,
                durationSeconds = 0,
                permissionDenied = true
            )
        }

        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBufferSize <= 0) {
            Log.w(TAG, "Invalid capture buffer size: $minBufferSize")
            return@withContext CaptureResult(ShortArray(0), sampleRate, 0, microphoneUnavailable = true)
        }

        var audioRecord: AudioRecord? = null
        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                minBufferSize * 2
            )
            if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                return@withContext CaptureResult(ShortArray(0), sampleRate, 0, microphoneUnavailable = true)
            }

            val chunks = ArrayList<ShortArray>()
            var totalSamples = 0L
            val maxSamples = sampleRate.toLong() * maxDurationSeconds
            val windowSamples = sampleRate.toLong() * windowSeconds
            var nextWindowAt = windowSamples
            var stopRequested = false
            val buffer = ShortArray(sampleRate / 10)
            audioRecord.startRecording()

            while (totalSamples < maxSamples && !stopRequested && currentCoroutineContext().isActive) {
                val read = audioRecord.read(buffer, 0, buffer.size)
                if (read > 0) {
                    chunks.add(buffer.copyOf(read))
                    totalSamples += read
                    var sum = 0.0
                    for (i in 0 until read) {
                        sum += buffer[i] * buffer[i]
                    }
                    onAmplitude((Math.sqrt(sum / read) / 32768.0).toFloat().coerceIn(0f, 1f))

                    while (totalSamples >= nextWindowAt) {
                        val windowSecondsHeard = (nextWindowAt / sampleRate).toInt()
                        val snapshot = combine(chunks, nextWindowAt)
                        stopRequested = onWindow(snapshot, windowSecondsHeard)
                        nextWindowAt += windowSamples
                        if (stopRequested) {
                            break
                        }
                    }
                } else if (read < 0) {
                    break
                }
            }

            try {
                audioRecord.stop()
            } catch (e: Exception) {
                Log.w(TAG, "AudioRecord stop failed: ${e.message}")
            }

            val pcm = combine(chunks, totalSamples)
            CaptureResult(
                pcm = pcm,
                sampleRate = sampleRate,
                durationSeconds = (pcm.size / sampleRate).toInt()
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Capture permission revoked mid-flight: ${e.message}")
            CaptureResult(ShortArray(0), sampleRate, 0, permissionDenied = true)
        } catch (e: Exception) {
            Log.e(TAG, "Capture failed: ${e.message}")
            CaptureResult(ShortArray(0), sampleRate, 0, microphoneUnavailable = true)
        } finally {
            try {
                audioRecord?.release()
            } catch (e: Exception) {
                Log.w(TAG, "AudioRecord release failed: ${e.message}")
            }
        }
    }

    private fun combine(chunks: List<ShortArray>, upTo: Long): ShortArray {
        val size = minOf(upTo, chunks.sumOf { it.size.toLong() }).toInt().coerceAtLeast(0)
        val out = ShortArray(size)
        var offset = 0
        for (chunk in chunks) {
            if (offset >= size) {
                break
            }
            val count = minOf(chunk.size, size - offset)
            System.arraycopy(chunk, 0, out, offset, count)
            offset += count
        }
        return out
    }

    companion object {
        private const val TAG = "AlgoRhythm_Capture"
    }
}
