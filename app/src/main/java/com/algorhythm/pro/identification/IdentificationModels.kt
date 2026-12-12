package com.algorhythm.pro.identification

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AcoustIdLookupResponse(
    val status: String? = null,
    val error: AcoustIdError? = null,
    val results: List<AcoustIdResult> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AcoustIdError(
    val code: Int? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class AcoustIdResult(
    val id: String? = null,
    val score: Double = 0.0,
    val duration: Int? = null,
    val recordings: List<AcoustIdRecording> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AcoustIdRecording(
    val id: String? = null,
    val title: String? = null,
    val duration: Int? = null,
    val artists: List<AcoustIdArtist> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AcoustIdArtist(
    val id: String? = null,
    val name: String? = null,
    val joinphrase: String? = null
)

@JsonClass(generateAdapter = true)
data class IdentifiedTrack(
    val title: String,
    val artist: String,
    val album: String = "",
    val genre: String = "",
    val mbid: String? = null,
    val acoustid: String? = null,
    val score: Float,
    val durationSeconds: Int? = null
)

sealed class IdentificationResult {
    data class Match(val track: IdentifiedTrack) : IdentificationResult()
    data object NoMatch : IdentificationResult()
    data class Failure(val reason: Reason) : IdentificationResult()

    enum class Reason {
        MISSING_API_KEY,
        NETWORK_ERROR,
        SERVICE_ERROR
    }
}
