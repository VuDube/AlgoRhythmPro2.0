package com.algorhythm.pro.identification

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class MusicBrainzRecording(
    val id: String? = null,
    val title: String? = null,
    val length: Long? = null,
    @Json(name = "artist-credit") val artistCredit: List<MusicBrainzArtistCredit> = emptyList(),
    val releases: List<MusicBrainzRelease> = emptyList(),
    val tags: List<MusicBrainzTag> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MusicBrainzArtistCredit(
    val name: String? = null,
    val joinphrase: String? = null,
    val artist: MusicBrainzArtist? = null
)

@JsonClass(generateAdapter = true)
data class MusicBrainzArtist(
    val id: String? = null,
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class MusicBrainzRelease(
    val id: String? = null,
    val title: String? = null,
    val date: String? = null
)

@JsonClass(generateAdapter = true)
data class MusicBrainzTag(
    val name: String? = null,
    val count: Int = 0
)

interface MusicBrainzService {
    @GET("ws/2/recording/{mbid}")
    suspend fun getRecording(
        @Path("mbid") mbid: String,
        @Query("inc") inc: String = "artist-credits+releases+tags",
        @Query("fmt") fmt: String = "json"
    ): MusicBrainzRecording
}

object MusicBrainzClient {
    const val BASE_URL = "https://musicbrainz.org/"
    const val USER_AGENT = "AlgoRhythmPro/2.0 (https://github.com/VuDube/AlgoRhythmPro2.0)"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
            )
        }
        .build()

    val service: MusicBrainzService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(MusicBrainzService::class.java)
    }
}
