package com.algorhythm.pro.network

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class LrcLibTrack(
    val id: Int? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val instrumental: Boolean = false
) {
    fun readableLyrics(): String? {
        if (instrumental) {
            return INSTRUMENTAL_MARKER
        }
        plainLyrics?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        return syncedLyrics
            ?.takeIf { it.isNotBlank() }
            ?.lineSequence()
            ?.mapNotNull { line ->
                val text = line.substringAfterLast(']')
                if (text.isBlank() && line.contains('[')) null else text
            }
            ?.joinToString("\n")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    companion object {
        const val INSTRUMENTAL_MARKER = "♪ Instrumental ♪"
    }
}

interface LrcLibApi {
    @GET("api/get")
    suspend fun getLyrics(
        @Query("artist_name") artistName: String,
        @Query("track_name") trackName: String
    ): LrcLibTrack

    @GET("api/search")
    suspend fun searchLyrics(
        @Query("q") query: String
    ): List<LrcLibTrack>
}

object LrcLibClient {
    const val BASE_URL = "https://lrclib.net/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "AlgoRhythmPro/2.1 (github.com/VuDube/AlgoRhythmPro2.0)")
                    .build()
            )
        }
        .build()

    val service: LrcLibApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(LrcLibApi::class.java)
    }
}
