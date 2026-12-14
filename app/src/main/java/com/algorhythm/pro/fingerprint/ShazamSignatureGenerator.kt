package com.algorhythm.pro.fingerprint

import kotlin.math.ln

class ShazamSignatureGenerator {

    fun generate(pcm: ShortArray, sampleRate: Int): Fingerprint {
        val samples = if (sampleRate == SAMPLE_RATE_HZ) {
            pcm
        } else {
            AudioResampler.resample(pcm, sampleRate, SAMPLE_RATE_HZ)
        }
        return fingerprintSamples(samples)
    }

    private fun fingerprintSamples(samples: ShortArray): Fingerprint {
        val window = RealFft.hannWindow(FRAME_LENGTH)
        val frames = Array(HISTORY_LENGTH) { HistoryFrame() }
        var count = 0
        val peaks = HashMap<FrequencyBand, MutableList<FrequencyPeak>>()
        val power = FloatArray(BIN_COUNT)
        val spread = FloatArray(BIN_COUNT)
        val buffer = ShortArray(FRAME_LENGTH)

        var hopStart = 0
        while (hopStart + HOP_LENGTH <= samples.size) {
            System.arraycopy(buffer, HOP_LENGTH, buffer, 0, FRAME_LENGTH - HOP_LENGTH)
            System.arraycopy(samples, hopStart, buffer, FRAME_LENGTH - HOP_LENGTH, HOP_LENGTH)
            hopStart += HOP_LENGTH

            RealFft.powerSpectrum(buffer, window, power)

            for (bin in 0 until BIN_COUNT - 2) {
                spread[bin] = maxOf(power[bin], power[bin + 1], power[bin + 2])
            }
            spread[BIN_COUNT - 2] = power[BIN_COUNT - 2]
            spread[BIN_COUNT - 1] = power[BIN_COUNT - 1]

            count++
            for (lag in SPREAD_BACK_LAGS) {
                val earlier = frames[slot(count, lag)].spread
                for (bin in 0 until BIN_COUNT) {
                    if (spread[bin] > earlier[bin]) {
                        earlier[bin] = spread[bin]
                    }
                }
            }
            frames[slot(count)].set(power, spread)

            if (count > PEAK_LAG) {
                pickPeaks(count, frames, peaks)
            }
        }

        return Fingerprint(
            sampleRateHz = SAMPLE_RATE_HZ,
            sampleCount = samples.size,
            peaksByBand = peaks
        )
    }

    private class HistoryFrame {
        val power = FloatArray(BIN_COUNT)
        val spread = FloatArray(BIN_COUNT)

        fun set(power: FloatArray, spread: FloatArray) {
            power.copyInto(this.power)
            spread.copyInto(this.spread)
        }
    }

    private fun slot(count: Int, lag: Int = 0): Int =
        (count + HISTORY_LENGTH - 1 - lag) % HISTORY_LENGTH

    private fun pickPeaks(
        count: Int,
        frames: Array<HistoryFrame>,
        peaks: HashMap<FrequencyBand, MutableList<FrequencyPeak>>
    ) {
        val frameIndex = count - 1 - PEAK_LAG
        val candidate = frames[slot(count, PEAK_LAG)].power
        val reference = frames[slot(count, REFERENCE_LAG)].spread
        val timeNeighbours = TIME_NEIGHBOUR_DISTANCES.flatMap { distance ->
            listOf(
                frames[slot(count, REFERENCE_LAG - distance)].spread,
                frames[slot(count, REFERENCE_LAG + distance)].spread
            )
        }

        for (bin in FIRST_PEAK_BIN..LAST_PEAK_BIN) {
            val power = candidate[bin]
            val below = bin - 1

            if (power < MIN_PEAK_POWER || power < reference[below]) {
                continue
            }

            var beatsFrequency = true
            for (distance in FREQUENCY_NEIGHBOUR_DISTANCES) {
                if (power <= reference[below - distance] || power <= reference[below + distance]) {
                    beatsFrequency = false
                    break
                }
            }
            if (!beatsFrequency) {
                continue
            }

            var beatsTime = true
            for (frame in timeNeighbours) {
                if (power <= frame[below]) {
                    beatsTime = false
                    break
                }
            }
            if (!beatsTime) {
                continue
            }

            val magnitude = logMagnitude(power)
            val refinedBin = refineBin(
                bin,
                logMagnitude(candidate[bin - 1]),
                magnitude,
                logMagnitude(candidate[bin + 1])
            )
            val frequencyHz = (refinedBin * REFINED_BIN_HZ_NUMERATOR) / REFINED_BIN_HZ_DENOMINATOR

            val band = FrequencyBand.containing(frequencyHz) ?: continue
            peaks.getOrPut(band) { ArrayList() }.add(
                FrequencyPeak(
                    frame = frameIndex,
                    magnitude = magnitude.toInt().coerceIn(0, 65535),
                    refinedBin = refinedBin
                )
            )
        }
    }

    private fun logMagnitude(power: Float): Float =
        ln(power).coerceAtLeast(MIN_PEAK_POWER) * 1477.3f + 6144.0f

    private fun refineBin(bin: Int, below: Float, peak: Float, above: Float): Int {
        val curvature = peak * 2.0f - below - above
        val vertexOffset = (above - below) * 32.0f / curvature
        return (bin * 64 + vertexOffset.toInt()) and 0xFFFF
    }

    companion object {
        const val SAMPLE_RATE_HZ = 16000

        private const val FRAME_LENGTH = 2048
        private const val HOP_LENGTH = 128
        private const val BIN_COUNT = FRAME_LENGTH / 2 + 1
        private const val HISTORY_LENGTH = 256
        private const val PEAK_LAG = 45
        private const val REFERENCE_LAG = 48
        private val FREQUENCY_NEIGHBOUR_DISTANCES = intArrayOf(2, 3, 6, 9)
        private val TIME_NEIGHBOUR_DISTANCES = intArrayOf(4, 7, 14, 21, 28, 35, 42)
        private val SPREAD_BACK_LAGS = intArrayOf(1, 3, 6)
        private const val FIRST_PEAK_BIN = 10
        private const val LAST_PEAK_BIN = 1014
        private const val MIN_PEAK_POWER = 1.0f / 64.0f
        private const val REFINED_BIN_HZ_NUMERATOR = 125
        private const val REFINED_BIN_HZ_DENOMINATOR = 1024
    }
}
