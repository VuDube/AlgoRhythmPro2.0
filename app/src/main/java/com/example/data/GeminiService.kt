package com.example.data

import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@JsonClass(generateAdapter = true)
data class GenerateContentRequest(
    val contents: List<Content>,
    val systemInstruction: Content? = null
)

@JsonClass(generateAdapter = true)
data class Content(
    val parts: List<Part>
)

@JsonClass(generateAdapter = true)
data class Part(
    val text: String? = null
)

@JsonClass(generateAdapter = true)
data class GenerateContentResponse(
    val candidates: List<Candidate>? = null
)

@JsonClass(generateAdapter = true)
data class Candidate(
    val content: Content
)

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

object RetrofitClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    val service: GeminiApiService by lazy {
        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
        retrofit.create(GeminiApiService::class.java)
    }
}

suspend fun synthesizeRhythmFlow(genre: String, characteristics: String, title: String, artist: String): String = withContext(Dispatchers.IO) {
    val apiKey = ConfigVault.getGeminiApiKey()
    if (apiKey.isEmpty() || apiKey.contains("MY_GEMINI_API_KEY")) {
        return@withContext "Please configure your Gemini API Key in the Settings Credentials Vault to enable real-time generative narrative synthesis."
    }
    
    val dynamicPrompt = "You are an advanced music analysis AI. Formulate a concise, sophisticated 3-sentence \"Rhythm Flow\" narrative explaining why a user hearing a track with these attributes: Genre: $genre, Characteristics: $characteristics, will match their current environmental mood. Title the track \"$title\" by $artist. Do not use generic introductory phrases."
    val request = GenerateContentRequest(
        contents = listOf(Content(parts = listOf(Part(text = dynamicPrompt)))),
        systemInstruction = Content(parts = listOf(Part(text = "You are an elite musicologist generating hyper-personalized listening insights. Only output the narrative.")))
    )

    try {
        val response = RetrofitClient.service.generateContent(apiKey, request)
        response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: "Sonic architecture matched, but flow synthesis was inconclusive."
    } catch (e: Exception) {
        "Acoustic synthesis interrupted: ${e.message}"
    }
}
