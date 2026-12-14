package com.algorhythm.pro.cactus

import com.algorhythm.pro.data.ClipEmbeddingDao
import com.algorhythm.pro.model.SavedClipEmbedding
import kotlin.math.pow

data class FallbackMatch(
    val trackId: String,
    val title: String,
    val artist: String,
    val score: Float
)

class WhistleFallbackEngine(
    private val dao: ClipEmbeddingDao,
    private val embedAudio: suspend (FloatArray) -> IntelligenceResult<FloatArray>
) {

    suspend fun match(pcm: ShortArray, sampleRateHz: Int): FallbackMatch? {
        if (sampleRateHz <= 0 || pcm.size < sampleRateHz * MIN_CLIP_SECONDS) {
            return null
        }
        val vector = when (val result = embedAudio(AudioVectors.toFloatPcm(pcm))) {
            is IntelligenceResult.Success -> result.value
            is IntelligenceResult.Failure -> return null
        }
        val clips = dao.getAllOnce()
        if (clips.isEmpty()) {
            return null
        }
        val scored = clips.mapNotNull { clip ->
            val dims = minOf(vector.size, clip.embedding.size / 2)
            if (dims <= 0) return@mapNotNull null
            val stored = decodePackedF16(clip.embedding, dims)
            clip to AudioVectors.cosine(vector, stored).toFloat()
        }
        return decide(scored)
    }

    companion object {
        const val MIN_CLIP_SECONDS = 3
        const val MATCH_THRESHOLD = 0.80f
        const val MATCH_MARGIN = 0.05f

        fun decide(scored: List<Pair<SavedClipEmbedding, Float>>): FallbackMatch? {
            if (scored.isEmpty()) {
                return null
            }
            val ranked = scored.sortedByDescending { it.second }
            val (best, bestScore) = ranked.first()
            if (bestScore < MATCH_THRESHOLD) {
                return null
            }
            if (ranked.size >= 2) {
                val runnerUp = ranked[1].second
                if (bestScore - runnerUp < MATCH_MARGIN && runnerUp >= MATCH_THRESHOLD) {
                    return null
                }
            }
            return FallbackMatch(best.trackId, best.title, best.artist, bestScore)
        }

        fun decodePackedF16(bytes: ByteArray, count: Int): FloatArray {
            val out = FloatArray(count)
            for (i in 0 until count) {
                val lo = bytes[2 * i].toInt() and 0xFF
                val hi = bytes[2 * i + 1].toInt() and 0xFF
                out[i] = halfBitsToFloat((hi shl 8) or lo)
            }
            return out
        }

        fun encodePackedF16(values: FloatArray): ByteArray {
            val bytes = ByteArray(values.size * 2)
            for (i in values.indices) {
                val bits = floatToHalfBits(values[i])
                bytes[2 * i] = (bits and 0xFF).toByte()
                bytes[2 * i + 1] = ((bits shr 8) and 0xFF).toByte()
            }
            return bytes
        }

        private fun halfBitsToFloat(hbits: Int): Float {
            val sign = (hbits and 0x8000) ushr 15
            val exp = (hbits and 0x7C00) ushr 10
            val frac = hbits and 0x03FF
            val value = when (exp) {
                0 -> if (frac == 0) 0f else frac * 5.9604645e-8f
                0x1F -> Float.NaN
                else -> (frac.toFloat() / 1024f + 1f) * 2f.pow((exp - 15).toFloat())
            }
            return if (sign == 1) -value else value
        }

        private fun floatToHalfBits(value: Float): Int {
            val fbits = value.toRawBits()
            val sign = (fbits ushr 16) and 0x8000
            val exp = ((fbits ushr 23) and 0xFF) - 127 + 15
            val frac = fbits and 0x007FFFFF
            return when {
                ((fbits ushr 23) and 0xFF) == 0xFF -> sign or 0x7C00 or (frac ushr 13)
                exp >= 0x1F -> sign or 0x7C00
                exp <= 0 -> if (exp < -10) sign else {
                    val subFrac = frac or 0x00800000
                    val shift = 14 - exp
                    sign or (subFrac shr shift)
                }
                else -> sign or (exp shl 10) or (frac ushr 13)
            }
        }
    }
}
