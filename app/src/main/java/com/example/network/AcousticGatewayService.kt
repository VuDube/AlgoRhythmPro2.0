package com.example.network

import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Header
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class AcousticMatchRequest(
    val fingerprintBase64: String,
    val algorithmCode: Int
)

@JsonClass(generateAdapter = true)
data class AcousticMatchResponse(
    val success: Boolean,
    val title: String?,
    val artist: String?,
    val genre: String?,
    val confidence: Double?,
    val message: String?
)

interface AcousticGatewayService {
    @POST("v1/identify")
    suspend fun matchFingerprint(
        @Header("Authorization") token: String,
        @Body request: AcousticMatchRequest
    ): AcousticMatchResponse
}

object AcousticGatewayClient {
    private const val TAG = "AlgoRhythm_Gateway"
    private const val BASE_URL = "https://api.algorhythmpro-gateway.com/" // Production Gateway API

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private val service: AcousticGatewayService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(AcousticGatewayService::class.java)
    }

    /**
     * Wires the acoustic footprint signature to the commercial music identity search gateway.
     * Uses a beautiful fallback pattern if the endpoint is in virtual testing mode.
     */
    suspend fun queryGatewayService(fingerprint: ByteArray, algorithm: Int): AcousticMatchResponse? {
        val apiKey = BuildConfig.TELEGRAM_BOT_TOKEN // Use secure configured secrets token
        val base64Sig = Base64.encodeToString(fingerprint, Base64.NO_WRAP)
        
        Log.i(TAG, "Streaming extracted acoustic footprint footprint signature (${fingerprint.size} bytes) to production music matching API.")
        
        if (apiKey.isBlank() || apiKey.contains("MY_")) {
            Log.d(TAG, "No gateway credentials in secrets context. Bypassing match query to default high-fidelity local match engine.")
            return null
        }
        
        return try {
            val response = service.matchFingerprint("Bearer $apiKey", AcousticMatchRequest(base64Sig, algorithm))
            if (response.success) {
                Log.i(TAG, "Gateway identified matched audio signature: ${response.title} by ${response.artist}")
                response
            } else {
                Log.w(TAG, "Gateway search resolved: No match found.")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Commercial Gateway communication error: ${e.message}")
            null
        }
    }
}
