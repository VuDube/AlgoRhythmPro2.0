package com.algorhythm.pro

import com.algorhythm.pro.fingerprint.AudioResampler
import com.algorhythm.pro.fingerprint.FrequencyBand
import com.algorhythm.pro.fingerprint.RealFft
import com.algorhythm.pro.fingerprint.ShazamSignatureGenerator
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShazamSignatureGeneratorTest {

    private fun tone(hz: Double, seconds: Double, sampleRate: Int = 16000, amplitude: Double = 12000.0): ShortArray {
        val count = (seconds * sampleRate).toInt()
        return ShortArray(count) { i ->
            (amplitude * sin(2.0 * PI * hz * i / sampleRate)).toInt().toShort()
        }
    }

    private fun probeSourceSample(timeSeconds: Double): Double {
        val left = 0.30 * sin(2.0 * PI * (300.0 + 180.0 * timeSeconds) * timeSeconds) +
            0.22 * sin(2.0 * PI * 1237.0 * timeSeconds) +
            0.16 * sin(2.0 * PI * 3001.0 * timeSeconds)
        val right = 0.28 * sin(2.0 * PI * (450.0 + 240.0 * timeSeconds) * timeSeconds) +
            0.20 * sin(2.0 * PI * 1601.0 * timeSeconds) +
            0.14 * sin(2.0 * PI * 2699.0 * timeSeconds)
        return (left + right) / 2.0
    }

    private fun probe(seconds: Double, sampleRate: Int = 16000): ShortArray {
        val count = (seconds * sampleRate).toInt()
        return ShortArray(count) { i ->
            (probeSourceSample(i.toDouble() / sampleRate) * 32767.0 * 0.9).toInt().toShort()
        }
    }

    @Test
    fun `fft recovers the peak bin of a pure tone`() {
        val window = RealFft.hannWindow(2048)
        val samples = tone(4000.0, 2048.0 / 16000, amplitude = 16000.0)
        val power = FloatArray(1025)
        RealFft.powerSpectrum(samples, window, power)

        val peakBin = power.indices.maxByOrNull { power[it] } ?: -1
        val expectedBin = Math.round(4000.0 * 2048 / 16000.0)
        assertTrue("peak at $peakBin, expected near $expectedBin", Math.abs(peakBin - expectedBin) <= 2)
        assertEquals(1025, power.size)
    }

    @Test
    fun `generator finds peaks across bands for a broadband probe`() {
        val fingerprint = ShazamSignatureGenerator().generate(probe(4.0), 16000)

        assertEquals(16000, fingerprint.sampleRateHz)
        assertEquals(16000 * 4, fingerprint.sampleCount)
        val total = fingerprint.peaksByBand.values.sumOf { it.size }
        assertTrue(
            "expected peaks, got ${fingerprint.peaksByBand.map { it.key to it.value.size }}",
            total > 40
        )
        assertTrue(fingerprint.peaksByBand.containsKey(FrequencyBand.Hz250To520))
        assertTrue(fingerprint.peaksByBand.containsKey(FrequencyBand.Hz520To1450))
        assertTrue(fingerprint.peaksByBand.containsKey(FrequencyBand.Hz1450To3500))
    }

    @Test
    fun `stationary tones yield no peaks because matching keys on transients`() {
        val fingerprint = ShazamSignatureGenerator().generate(tone(1000.0, 4.0), 16000)

        assertTrue(fingerprint.peaksByBand.isEmpty())
    }

    @Test
    fun `generator output is deterministic`() {
        val samples = probe(3.0)
        val first = ShazamSignatureGenerator().generate(samples, 16000).toDataUri()
        val second = ShazamSignatureGenerator().generate(samples, 16000).toDataUri()

        assertEquals(first, second)
    }

    @Test
    fun `input at another rate is resampled and still produces peaks`() {
        val fingerprint = ShazamSignatureGenerator().generate(probe(4.0, 44100), 44100)

        assertEquals(16000, fingerprint.sampleRateHz)
        assertEquals(4 * 16000, fingerprint.sampleCount)
        val total = fingerprint.peaksByBand.values.sumOf { it.size }
        assertTrue(
            "expected peaks after resampling, got ${fingerprint.peaksByBand.map { it.key to it.value.size }}",
            total > 20
        )
    }

    @Test
    fun `short input yields an empty signature without crashing`() {
        val fingerprint = ShazamSignatureGenerator().generate(ShortArray(100), 16000)

        assertEquals(100, fingerprint.sampleCount)
        assertTrue(fingerprint.peaksByBand.isEmpty())
        assertTrue(fingerprint.toDataUri().startsWith("data:audio/vnd.shazam.sig;base64,"))
    }

    @Test
    fun `resampler preserves tone frequency and scales length`() {
        val count = 44100 * 2
        val samples = ShortArray(count) { i ->
            (12000.0 * sin(2.0 * PI * 2000.0 * i / 44100.0)).toInt().toShort()
        }

        val resampled = AudioResampler.resample(samples, 44100, 16000)

        assertEquals(32000, resampled.size)
        val window = RealFft.hannWindow(2048)
        val power = FloatArray(1025)
        RealFft.powerSpectrum(resampled.copyOfRange(0, 2048), window, power)
        val peakBin = power.indices.maxByOrNull { power[it] } ?: -1
        val expectedBin = Math.round(2000.0 * 2048.0 / 16000.0)
        assertTrue("peak at $peakBin, expected near $expectedBin", Math.abs(peakBin - expectedBin) <= 3)
    }

    @Test
    fun `resampler returns input unchanged for matching rates`() {
        val samples = tone(500.0, 1.0)
        assertEquals(samples, AudioResampler.resample(samples, 16000, 16000))
        assertTrue(AudioResampler.resample(ShortArray(0), 44100, 16000).isEmpty())
    }
}
