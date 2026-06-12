package com.example.network

import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class ITunesSearchResponse(
    val resultCount: Int,
    val results: List<ITunesTrack>
)

@JsonClass(generateAdapter = true)
data class ITunesTrack(
    val trackId: Long?,
    val trackName: String?,
    val artistName: String?,
    val primaryGenreName: String?,
    val previewUrl: String?,
    val artworkUrl100: String?,
    val trackViewUrl: String?,
    val releaseDate: String?
)

interface ITunesApiService {
    @GET("search")
    suspend fun searchTrack(
        @Query("term") term: String,
        @Query("media") media: String = "music",
        @Query("limit") limit: Int = 5
    ): ITunesSearchResponse
}

object ITunesClient {
    private const val BASE_URL = "https://itunes.apple.com/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    val service: ITunesApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(ITunesApiService::class.java)
    }
}
