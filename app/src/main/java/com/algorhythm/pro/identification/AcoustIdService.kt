package com.algorhythm.pro.identification

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface AcoustIdApi {
    @GET("v2/lookup")
    suspend fun lookup(
        @Query("client") clientKey: String,
        @Query("meta") meta: String = "recordings",
        @Query("duration") duration: Int,
        @Query("fingerprint") fingerprint: String
    ): AcoustIdLookupResponse
}

object AcoustIdClient {
    const val BASE_URL = "https://api.acoustid.org/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val service: AcoustIdApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(AcoustIdApi::class.java)
    }
}
