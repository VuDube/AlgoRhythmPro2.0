package com.algorhythm.pro.network

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.util.UUID
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@JsonClass(generateAdapter = true)
data class ShazamLookupBody(
    val timezone: String,
    val signature: ShazamSignaturePayload,
    val timestamp: Long,
    val context: Map<String, String> = emptyMap(),
    val geolocation: Map<String, String> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class ShazamSignaturePayload(
    val uri: String,
    val samplems: Int
)

@JsonClass(generateAdapter = true)
data class ShazamLookupResponse(
    val track: ShazamTrack? = null,
    val matches: List<ShazamMatch> = emptyList(),
    val timestamp: Long? = null
)

@JsonClass(generateAdapter = true)
data class ShazamMatch(
    val id: String? = null,
    val offset: Int? = null,
    val timeskew: Double? = null,
    val frequencyskew: Double? = null
)

@JsonClass(generateAdapter = true)
data class ShazamTrack(
    val key: String? = null,
    val title: String? = null,
    val subtitle: String? = null,
    val url: String? = null,
    val share: ShazamShare? = null,
    val images: ShazamImages? = null
)

@JsonClass(generateAdapter = true)
data class ShazamShare(
    val image: String? = null
)

@JsonClass(generateAdapter = true)
data class ShazamImages(
    val coverart: String? = null,
    val coverart_hq: String? = null,
    val background: String? = null
)

data class ShazamMatchResult(
    val title: String,
    val artist: String,
    val trackKey: String?,
    val artworkUrl: String?,
    val trackUrl: String?
)

class ShazamUnavailableException(
    val retryAfterSeconds: Long?,
    message: String
) : Exception(message)

class ShazamRecognitionClient(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val okHttpClient: OkHttpClient = defaultHttpClient()
) {

    private val moshi = Moshi.Builder().build()
    private val bodyAdapter = moshi.adapter(ShazamLookupBody::class.java)
    private val responseAdapter = moshi.adapter(ShazamLookupResponse::class.java)

    fun lookup(signatureDataUri: String, durationMs: Int): ShazamMatchResult? {
        val language = java.util.Locale.getDefault().language.ifBlank { "en" }
        val country = java.util.Locale.getDefault().country.ifBlank { "US" }
        val timestamp = System.currentTimeMillis()
        val body = ShazamLookupBody(
            timezone = java.util.TimeZone.getDefault().id,
            signature = ShazamSignaturePayload(uri = signatureDataUri, samplems = durationMs),
            timestamp = timestamp
        )

        val url = baseUrl.format(language, country, uuid(), uuid())
        val request = Request.Builder()
            .url(url)
            .header("X-Shazam-Platform", "IPHONE")
            .header("X-Shazam-AppVersion", "14.1.0")
            .header("Accept", "*/*")
            .header("Accept-Language", language)
            .post(bodyAdapter.toJson(body).toRequestBody("application/json".toMediaType()))
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            when {
                response.code == 429 || response.code >= 500 -> {
                    throw ShazamUnavailableException(
                        retryAfterSeconds = response.header("Retry-After")?.toLongOrNull(),
                        message = "Song service busy (HTTP ${response.code})"
                    )
                }
                !response.isSuccessful -> {
                    throw ShazamUnavailableException(
                        retryAfterSeconds = null,
                        message = "Song service error (HTTP ${response.code})"
                    )
                }
            }

            val payload = response.body?.string().orEmpty()
            val parsed = responseAdapter.fromJson(payload) ?: return null
            val track = parsed.track ?: return null
            val title = track.title?.trim().orEmpty()
            if (title.isEmpty()) {
                return null
            }
            val artist = track.subtitle
                ?.substringBefore("•")
                ?.trim()
                .orEmpty()
                .ifBlank { "Unknown artist" }
            return ShazamMatchResult(
                title = title,
                artist = artist,
                trackKey = track.key,
                artworkUrl = track.images?.coverart_hq
                    ?: track.images?.coverart
                    ?: track.share?.image,
                trackUrl = track.url
            )
        }
    }

    companion object {
        const val DEFAULT_BASE_URL =
            "https://amp.shazam.com/discovery/v5/%s/%s/android/-/tag/%s/%s" +
                "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3" +
                "&sharehub=true&hubv5minorversion=v5.1&hidelb=true&video=v3"

        private fun uuid(): String = UUID.randomUUID().toString().uppercase()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
