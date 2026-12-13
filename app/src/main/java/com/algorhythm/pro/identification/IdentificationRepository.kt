package com.algorhythm.pro.identification

import android.util.Log
import com.algorhythm.pro.data.ConfigVault

class IdentificationRepository(
    private val acoustidApi: AcoustIdApi = AcoustIdClient.service,
    private val musicBrainzService: MusicBrainzService = MusicBrainzClient.service
) {

    suspend fun identify(
        fingerprint: String,
        captureDurationSeconds: Int
    ): IdentificationResult {
        val clientKey = ConfigVault.getAcoustidClientKey()
        if (fingerprint.isBlank()) {
            return IdentificationResult.NoMatch
        }
        if (clientKey.isBlank()) {
            return IdentificationResult.Failure(IdentificationResult.Reason.MISSING_API_KEY)
        }

        val duration = if (captureDurationSeconds > 0) captureDurationSeconds else 12
        val lookup = try {
            acoustidApi.lookup(
                clientKey = clientKey,
                duration = duration,
                fingerprint = fingerprint
            )
        } catch (e: Exception) {
            Log.e(TAG, "AcoustID lookup failed: ${e.message}")
            return IdentificationResult.Failure(IdentificationResult.Reason.NETWORK_ERROR)
        }

        lookup.error?.let { error ->
            Log.e(TAG, "AcoustID service error ${error.code}: ${error.message}")
            return IdentificationResult.Failure(IdentificationResult.Reason.SERVICE_ERROR)
        }

        val best = lookup.results
            .filter { it.recordings.isNotEmpty() }
            .maxByOrNull { it.score }
            ?: return IdentificationResult.NoMatch

        val recording = best.recordings.first()
        val title = recording.title?.trim().orEmpty()
        if (title.isEmpty()) {
            return IdentificationResult.NoMatch
        }
        val artist = recording.artists
            .mapNotNull { it.name }
            .joinToString(separator = "") { artistName ->
                val join = recording.artists
                    .firstOrNull { it.name == artistName }?.joinphrase.orEmpty()
                artistName + join
            }
            .ifBlank { "Unknown artist" }

        var album = ""
        var genre = ""
        var durationSeconds: Int? = recording.duration
        recording.id?.let { mbid ->
            try {
                val details = musicBrainzService.getRecording(mbid)
                album = details.releases.firstOrNull()?.title.orEmpty()
                genre = details.tags.maxByOrNull { it.count }?.name.orEmpty()
                details.length?.let { lengthMs ->
                    if (lengthMs > 0) durationSeconds = (lengthMs / 1000L).toInt()
                }
            } catch (e: Exception) {
                Log.w(TAG, "MusicBrainz enrichment skipped: ${e.message}")
            }
        }

        return IdentificationResult.Match(
            IdentifiedTrack(
                title = title,
                artist = artist,
                album = album,
                genre = genre,
                mbid = recording.id,
                acoustid = best.id,
                score = best.score.toFloat().coerceIn(0f, 1f),
                durationSeconds = durationSeconds
            )
        )
    }

    companion object {
        private const val TAG = "Algorhythm_Identify"
    }
}
