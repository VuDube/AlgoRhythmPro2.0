package com.algorhythm.pro.data

import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GenerateContentRequest(
    val contents: List<Content>,
    val systemInstruction: Content? = null,
    val generationConfig: GenerationConfig? = null
)

@JsonClass(generateAdapter = true)
data class GenerationConfig(
    val temperature: Double? = null,
    val maxOutputTokens: Int? = null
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
    val content: Content? = null,
    val finishReason: String? = null
)

interface GeminiApiService {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Query("key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

object GeminiClient {
    const val BASE_URL = "https://generativelanguage.googleapis.com/"

    val candidateModels = listOf(
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-2.0-flash"
    )

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val service: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(GeminiApiService::class.java)
    }
}

suspend fun synthesizeRhythmFlow(genre: String, characteristics: String, title: String, artist: String): String =
    withContext(Dispatchers.IO) {
        val apiKey = ConfigVault.getGeminiApiKey()
        if (apiKey.isBlank()) {
            return@withContext ""
        }

        val dynamicPrompt =
            "You are an elite musicologist. Write a concise, warm 3-sentence insight explaining why " +
                "the track \"$title\" by $artist (Genre: $genre, Characteristics: $characteristics) " +
                "fits a listener's current mood. Do not use generic introductory phrases. Output only the insight."
        val request = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = dynamicPrompt)))),
            systemInstruction = Content(
                parts = listOf(
                    Part(text = "You generate hyper-personalized listening insights. Output only the insight text.")
                )
            ),
            generationConfig = GenerationConfig(temperature = 0.8, maxOutputTokens = 300)
        )

        for (model in GeminiClient.candidateModels) {
            try {
                val response = GeminiClient.service.generateContent(model, apiKey, request)
                val text = response.candidates?.firstOrNull()?.content?.parts
                    ?.firstNotNullOfOrNull { it.text }
                if (!text.isNullOrBlank()) {
                    return@withContext text.trim()
                }
            } catch (e: Exception) {
                continue
            }
        }
        ""
    }
