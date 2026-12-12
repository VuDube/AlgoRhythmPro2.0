package com.algorhythm.pro.network

import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class ITunesSearchResponse(
    val resultCount: Int = 0,
    val results: List<ITunesTrack> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ITunesTrack(
    val trackId: Long? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val collectionName: String? = null,
    val primaryGenreName: String? = null,
    val previewUrl: String? = null,
    val artworkUrl100: String? = null,
    val trackViewUrl: String? = null,
    val releaseDate: String? = null
) {
    val artworkUrlLarge: String?
        get() = artworkUrl100?.replace("100x100", "600x600")
}

interface ITunesApiService {
    @GET("search")
    suspend fun searchTrack(
        @Query("term") term: String,
        @Query("media") media: String = "music",
        @Query("limit") limit: Int = 10
    ): ITunesSearchResponse
}

interface ITunesClient {
    val service: ITunesApiService

    companion object {
        const val BASE_URL = "https://itunes.apple.com/"
    }
}

object ITunesDefaultClient : ITunesClient {
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    override val service: ITunesApiService by lazy {
        Retrofit.Builder()
            .baseUrl(ITunesClient.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(ITunesApiService::class.java)
    }
}
