package com.algorhythm.pro.fingerprint

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

object AudioResampler {

    private const val TAPS = 48

    fun resample(input: ShortArray, inRate: Int, outRate: Int): ShortArray {
        if (input.isEmpty() || inRate == outRate) {
            return input
        }
        require(inRate > 0 && outRate > 0) { "Sample rates must be positive" }

        val outLength = ((input.size.toLong() * outRate) / inRate).toInt()
        if (outLength <= 0) {
            return ShortArray(0)
        }

        val cutoff = 0.45 * minOf(1.0, outRate.toDouble() / inRate.toDouble())
        val output = ShortArray(outLength)
        val step = inRate.toDouble() / outRate.toDouble()

        for (j in 0 until outLength) {
            val t = j * step
            val center = floor(t).toInt()
            var accumulator = 0.0
            for (k in -TAPS / 2 until TAPS / 2) {
                val index = center + k
                if (index < 0 || index >= input.size) {
                    continue
                }
                val x = t - index
                val sinc = if (x == 0.0) 1.0 else sin(Math.PI * cutoff * x) / (Math.PI * cutoff * x)
                val window = 0.5 * (1.0 + cos(Math.PI * (x / TAPS)))
                accumulator += input[index] * 2.0 * cutoff * sinc * window
            }
            output[j] = accumulator.coerceIn(-32768.0, 32767.0).toInt().toShort()
        }
        return output
    }
}
