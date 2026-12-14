package com.algorhythm.pro.data

import android.content.Context
import android.content.SharedPreferences
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class LiveLookupPolicy(
    val enabled: Boolean,
    val minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
    val voiceEnabled: Boolean = true,
    val visualEnabled: Boolean = true,
    val ambientEnabled: Boolean = true
) {
    companion object {
        const val DEFAULT_MIN_INTERVAL_MS = 1000L
        val DEFAULT = LiveLookupPolicy(enabled = true)
    }
}

class RemoteConfig(
    private val context: Context,
    private val configUrl: String = DEFAULT_CONFIG_URL,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
    private val clock: () -> Long = System::currentTimeMillis
) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentPolicy(): LiveLookupPolicy {
        val cachedAt = prefs.getLong(KEY_FETCHED_AT, 0L)
        val now = clock()
        if (now - cachedAt < CACHE_TTL_MS) {
            return policyFromPrefs()
        }
        return refresh().fold(
            onSuccess = { it },
            onFailure = { policyFromPrefs() }
        )
    }

    fun refresh(): Result<LiveLookupPolicy> {
        val builder = Request.Builder().url(configUrl)
        val etag = prefs.getString(KEY_ETAG, null)
        if (etag != null) {
            builder.header("If-None-Match", etag)
        }

        return try {
            okHttpClient.newCall(builder.build()).execute().use { response ->
                when {
                    response.code == 304 -> {
                        touchFetchedAt()
                        Result.success(policyFromPrefs())
                    }
                    !response.isSuccessful -> {
                        Result.failure(IllegalStateException("Config fetch HTTP ${response.code}"))
                    }
                    else -> {
                        val payload = response.body?.string().orEmpty()
                        val policy = parsePolicy(payload)
                        val editor = prefs.edit()
                            .putBoolean(KEY_ENABLED, policy.enabled)
                            .putLong(KEY_MIN_INTERVAL_MS, policy.minIntervalMs)
                            .putBoolean(KEY_VOICE_ENABLED, policy.voiceEnabled)
                            .putBoolean(KEY_VISUAL_ENABLED, policy.visualEnabled)
                            .putBoolean(KEY_AMBIENT_ENABLED, policy.ambientEnabled)
                            .putLong(KEY_FETCHED_AT, clock())
                        response.header("ETag")?.let { editor.putString(KEY_ETAG, it) }
                        editor.apply()
                        Result.success(policy)
                    }
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun policyFromPrefs(): LiveLookupPolicy = LiveLookupPolicy(
        enabled = prefs.getBoolean(KEY_ENABLED, LiveLookupPolicy.DEFAULT.enabled),
        minIntervalMs = prefs.getLong(
            KEY_MIN_INTERVAL_MS,
            LiveLookupPolicy.DEFAULT_MIN_INTERVAL_MS
        ).coerceAtLeast(0L),
        voiceEnabled = prefs.getBoolean(KEY_VOICE_ENABLED, true),
        visualEnabled = prefs.getBoolean(KEY_VISUAL_ENABLED, true),
        ambientEnabled = prefs.getBoolean(KEY_AMBIENT_ENABLED, true)
    )

    private fun touchFetchedAt() {
        prefs.edit().putLong(KEY_FETCHED_AT, clock()).apply()
    }

    companion object {
        const val DEFAULT_CONFIG_URL =
            "https://raw.githubusercontent.com/VuDube/AlgoRhythmPro2.0/main/remote-config.json"
        private const val PREFS_NAME = "algorhythm_remote_config"
        private const val KEY_ENABLED = "live_lookup_enabled"
        private const val KEY_MIN_INTERVAL_MS = "live_lookup_min_interval_ms"
        private const val KEY_VOICE_ENABLED = "voice_enabled"
        private const val KEY_VISUAL_ENABLED = "visual_enabled"
        private const val KEY_AMBIENT_ENABLED = "ambient_enabled"
        private const val KEY_FETCHED_AT = "fetched_at"
        private const val KEY_ETAG = "etag"
        private const val CACHE_TTL_MS = 6L * 60 * 60 * 1000

        fun parsePolicy(payload: String): LiveLookupPolicy {
            if (payload.isBlank()) {
                return LiveLookupPolicy.DEFAULT
            }
            val enabledMatch = Regex("\"liveLookupEnabled\"\\s*:\\s*(true|false)")
                .find(payload)?.groupValues?.get(1)
            val intervalMatch = Regex("\"liveLookupMinIntervalMs\"\\s*:\\s*(\\d+)")
                .find(payload)?.groupValues?.get(1)
            val voiceMatch = Regex("\"voiceEnabled\"\\s*:\\s*(true|false)")
                .find(payload)?.groupValues?.get(1)
            val visualMatch = Regex("\"visualEnabled\"\\s*:\\s*(true|false)")
                .find(payload)?.groupValues?.get(1)
            val ambientMatch = Regex("\"ambientEnabled\"\\s*:\\s*(true|false)")
                .find(payload)?.groupValues?.get(1)
            return LiveLookupPolicy(
                enabled = enabledMatch?.toBoolean() ?: LiveLookupPolicy.DEFAULT.enabled,
                minIntervalMs = intervalMatch?.toLongOrNull()
                    ?: LiveLookupPolicy.DEFAULT_MIN_INTERVAL_MS,
                voiceEnabled = voiceMatch?.toBoolean() ?: true,
                visualEnabled = visualMatch?.toBoolean() ?: true,
                ambientEnabled = ambientMatch?.toBoolean() ?: true
            )
        }
    }
}
