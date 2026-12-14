package com.algorhythm.pro.cactus

import kotlin.math.sqrt

object AudioVectors {

    fun toFloatPcm(pcm: ShortArray): FloatArray {
        val out = FloatArray(pcm.size)
        for (i in pcm.indices) {
            out[i] = pcm[i] / 32768.0f
        }
        return out
    }

    fun cosine(a: FloatArray, b: FloatArray): Double {
        if (a.isEmpty() || a.size != b.size) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i].toDouble()
            normB += b[i] * b[i].toDouble()
        }
        val denominator = sqrt(normA) * sqrt(normB)
        if (denominator == 0.0) return 0.0
        return dot / denominator
    }
}
