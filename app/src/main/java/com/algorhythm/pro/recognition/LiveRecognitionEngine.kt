package com.algorhythm.pro.recognition

import android.content.Context
import android.util.Log
import com.algorhythm.pro.data.LiveLookupPolicy
import com.algorhythm.pro.data.RemoteConfig
import com.algorhythm.pro.fingerprint.ShazamSignatureGenerator
import com.algorhythm.pro.network.ShazamMatchResult
import com.algorhythm.pro.network.ShazamRecognitionClient
import com.algorhythm.pro.network.ShazamUnavailableException

sealed class LiveResult {
    data class Match(val track: ShazamMatchResult, val listenedSeconds: Int) : LiveResult()
    data object NoMatch : LiveResult()
    data class Failure(val reason: Reason) : LiveResult()

    enum class Reason {
        NO_AUDIO,
        DISABLED,
        RATE_LIMITED,
        NETWORK_ERROR
    }
}

class LiveRecognitionEngine(
    private val context: Context,
    private val captureEngine: AudioCaptureEngine = AudioCaptureEngine(),
    private val signatureGenerator: ShazamSignatureGenerator = ShazamSignatureGenerator(),
    private val client: ShazamRecognitionClient = ShazamRecognitionClient(),
    private val remoteConfig: RemoteConfig? = null
) {

    private var lastRequestAt = 0L

    fun policySnapshot(): LiveLookupPolicy =
        remoteConfig?.currentPolicy() ?: LiveLookupPolicy.DEFAULT

    suspend fun recognize(onAmplitude: (Float) -> Unit = {}): LiveResult {
        val policy = remoteConfig?.currentPolicy() ?: LiveLookupPolicy.DEFAULT
        if (!policy.enabled) {
            return LiveResult.Failure(LiveResult.Reason.DISABLED)
        }

        var throttles = 0
        var stopReason: LiveResult? = null

        val capture = captureEngine.captureStreaming(
            context = context,
            sampleRate = ShazamSignatureGenerator.SAMPLE_RATE_HZ,
            maxDurationSeconds = MAX_LISTEN_SECONDS,
            windowSeconds = WINDOW_SECONDS,
            onWindow = { pcm, seconds ->
                when (val decision = attempt(pcm, seconds, policy, throttles)) {
                    is AttemptDecision.Match -> {
                        stopReason = LiveResult.Match(decision.track, seconds)
                        true
                    }
                    is AttemptDecision.Retry -> {
                        throttles = decision.throttles
                        false
                    }
                    is AttemptDecision.GiveUp -> {
                        throttles = decision.throttles
                        stopReason = LiveResult.Failure(
                            if (decision.rateLimited) {
                                LiveResult.Reason.RATE_LIMITED
                            } else {
                                LiveResult.Reason.NETWORK_ERROR
                            }
                        )
                        true
                    }
                }
            },
            onAmplitude = onAmplitude
        )

        stopReason?.let { return it }

        if (capture.pcm.isEmpty()) {
            return if (capture.permissionDenied || capture.microphoneUnavailable) {
                LiveResult.Failure(LiveResult.Reason.NO_AUDIO)
            } else {
                LiveResult.NoMatch
            }
        }
        return LiveResult.NoMatch
    }

    private sealed class AttemptDecision {
        data class Match(val track: ShazamMatchResult) : AttemptDecision()
        data class Retry(val throttles: Int) : AttemptDecision()
        data class GiveUp(val throttles: Int, val rateLimited: Boolean) : AttemptDecision()
    }

    private fun attempt(
        pcm: ShortArray,
        seconds: Int,
        policy: LiveLookupPolicy,
        throttles: Int
    ): AttemptDecision {
        if (pcm.size < ShazamSignatureGenerator.SAMPLE_RATE_HZ * MIN_USABLE_SECONDS) {
            return AttemptDecision.Retry(throttles)
        }
        val fingerprint = try {
            signatureGenerator.generate(pcm, ShazamSignatureGenerator.SAMPLE_RATE_HZ)
        } catch (e: Exception) {
            Log.w(TAG, "Signature generation failed: ${e.message}")
            return AttemptDecision.Retry(throttles)
        }
        if (fingerprint.sampleCount <= 0) {
            return AttemptDecision.Retry(throttles)
        }

        val waitMs = backoffDelayMs(throttles)
        val floorMs = maxOf(waitMs, policy.minIntervalMs)
        val sinceLast = System.currentTimeMillis() - lastRequestAt
        if (lastRequestAt > 0 && sinceLast in 0 until floorMs) {
            try {
                Thread.sleep(floorMs - sinceLast)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                return AttemptDecision.GiveUp(throttles, rateLimited = false)
            }
        }

        return try {
            lastRequestAt = System.currentTimeMillis()
            val result = client.lookup(fingerprint.toDataUri(), fingerprint.durationMs())
            if (result != null) {
                AttemptDecision.Match(result)
            } else {
                AttemptDecision.Retry(throttles)
            }
        } catch (e: ShazamUnavailableException) {
            val next = throttles + 1
            if (e.retryAfterSeconds != null && e.retryAfterSeconds > MAX_BACKOFF_SECONDS) {
                AttemptDecision.GiveUp(next, rateLimited = true)
            } else if (next >= MAX_THROTTLE_ATTEMPTS) {
                AttemptDecision.GiveUp(next, rateLimited = e.retryAfterSeconds != null)
            } else {
                Log.w(TAG, "Song service throttled (attempt $next): ${e.message}")
                AttemptDecision.Retry(next)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Song lookup failed: ${e.message}")
            AttemptDecision.Retry(throttles)
        }
    }

    private fun backoffDelayMs(throttles: Int): Long {
        if (throttles <= 0) {
            return 0L
        }
        val exponent = throttles.coerceAtMost(8)
        return (1000L shl (exponent - 1)) + (0..250L).random()
    }

    companion object {
        private const val TAG = "AlgoRhythm_Live"
        private const val WINDOW_SECONDS = 3
        private const val MAX_LISTEN_SECONDS = 12
        private const val MIN_USABLE_SECONDS = 2
        private const val MAX_THROTTLE_ATTEMPTS = 3
        private const val MAX_BACKOFF_SECONDS = 300L
    }
}
