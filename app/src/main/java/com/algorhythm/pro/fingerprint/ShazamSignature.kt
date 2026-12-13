package com.algorhythm.pro.fingerprint

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32

data class FrequencyPeak(
    val frame: Int,
    val magnitude: Int,
    val refinedBin: Int
)

enum class FrequencyBand(val index: Int) {
    Hz250To520(0),
    Hz520To1450(1),
    Hz1450To3500(2),
    Hz3500To5500(3);

    companion object {
        fun containing(frequencyHz: Int): FrequencyBand? = when (frequencyHz) {
            in 250..519 -> Hz250To520
            in 520..1449 -> Hz520To1450
            in 1450..3499 -> Hz1450To3500
            in 3500..5500 -> Hz3500To5500
            else -> null
        }
    }
}

data class Fingerprint(
    val sampleRateHz: Int,
    val sampleCount: Int,
    val peaksByBand: Map<FrequencyBand, List<FrequencyPeak>>
) {
    fun durationMs(): Int = (sampleCount.toFloat() / sampleRateHz.toFloat() * 1000.0f).toInt()

    fun encode(): ByteArray {
        val bands = peaksByBand.entries.sortedBy { it.key.index }

        val body = ByteArrayOutputStream()
        for ((band, peaks) in bands) {
            val encoded = encodePeaks(peaks)
            body.write(int32Le(BAND_MARKER_BASE + band.index))
            body.write(int32Le(encoded.size))
            body.write(encoded)
            var padding = (4 - encoded.size % 4) % 4
            while (padding-- > 0) {
                body.write(0)
            }
        }

        val bodyBytes = body.toByteArray()
        val bodyLength = bodyBytes.size + 8
        val paddedSampleCount = sampleCount + (sampleRateHz.toLong() * 24 / 100).toInt()

        val header = ByteArrayOutputStream()
        header.write(int32Le(HEADER_MAGIC))
        header.write(int32Le(0))
        header.write(int32Le(bodyLength))
        header.write(int32Le(HEADER_SECOND_MAGIC))
        header.write(int32Le(0))
        header.write(int32Le(0))
        header.write(int32Le(0))
        header.write(int32Le(sampleRateId(sampleRateHz) shl SAMPLE_RATE_ID_SHIFT))
        header.write(int32Le(0))
        header.write(int32Le(0))
        header.write(int32Le(paddedSampleCount))
        header.write(int32Le(HEADER_FIXED_VALUE))
        header.write(int32Le(BODY_MAGIC))
        header.write(int32Le(bodyLength))

        val signature = ByteArrayOutputStream()
        val headerBytes = header.toByteArray()
        signature.write(headerBytes)
        signature.write(bodyBytes)

        val bytes = signature.toByteArray()
        val crc = CRC32()
        crc.update(bytes, 8, bytes.size - 8)
        val checksum = crc.value.toInt()
        bytes[4] = (checksum and 0xFF).toByte()
        bytes[5] = ((checksum shr 8) and 0xFF).toByte()
        bytes[6] = ((checksum shr 16) and 0xFF).toByte()
        bytes[7] = ((checksum shr 24) and 0xFF).toByte()

        return bytes
    }

    fun toDataUri(): String =
        DATA_URI_PREFIX + base64(encode())

    private fun encodePeaks(peaks: List<FrequencyPeak>): ByteArray {
        val encoded = ByteArrayOutputStream(peaks.size * 5)
        var previousFrame = 0
        for (peak in peaks) {
            var delta = peak.frame - previousFrame
            if (delta >= FRAME_ESCAPE) {
                encoded.write(FRAME_ESCAPE)
                encoded.write(int32Le(peak.frame))
                delta = 0
            }
            encoded.write(delta)
            encoded.write(peak.magnitude and 0xFF)
            encoded.write((peak.magnitude shr 8) and 0xFF)
            encoded.write(peak.refinedBin and 0xFF)
            encoded.write((peak.refinedBin shr 8) and 0xFF)
            previousFrame = peak.frame
        }
        return encoded.toByteArray()
    }

    companion object {
        fun sampleRateId(sampleRateHz: Int): Int = when (sampleRateHz) {
            8000 -> 1
            11025 -> 2
            16000 -> 3
            32000 -> 4
            44100 -> 5
            48000 -> 6
            else -> throw IllegalArgumentException("Invalid sample rate $sampleRateHz for a signature")
        }

        fun int32Le(value: Int): ByteArray = byteArrayOf(
            (value and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte(),
            ((value shr 16) and 0xFF).toByte(),
            ((value shr 24) and 0xFF).toByte()
        )
    }
}

private const val DATA_URI_PREFIX = "data:audio/vnd.shazam.sig;base64,"

private const val BASE64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

private fun base64(bytes: ByteArray): String {
    val out = StringBuilder((bytes.size + 2) / 3 * 4)
    var i = 0
    while (i + 3 <= bytes.size) {
        val value = ((bytes[i].toInt() and 0xFF) shl 16) or
            ((bytes[i + 1].toInt() and 0xFF) shl 8) or
            (bytes[i + 2].toInt() and 0xFF)
        out.append(BASE64_ALPHABET[(value shr 18) and 0x3F])
        out.append(BASE64_ALPHABET[(value shr 12) and 0x3F])
        out.append(BASE64_ALPHABET[(value shr 6) and 0x3F])
        out.append(BASE64_ALPHABET[value and 0x3F])
        i += 3
    }
    val remaining = bytes.size - i
    if (remaining == 1) {
        val value = (bytes[i].toInt() and 0xFF) shl 16
        out.append(BASE64_ALPHABET[(value shr 18) and 0x3F])
        out.append(BASE64_ALPHABET[(value shr 12) and 0x3F])
        out.append("==")
    } else if (remaining == 2) {
        val value = ((bytes[i].toInt() and 0xFF) shl 16) or
            ((bytes[i + 1].toInt() and 0xFF) shl 8)
        out.append(BASE64_ALPHABET[(value shr 18) and 0x3F])
        out.append(BASE64_ALPHABET[(value shr 12) and 0x3F])
        out.append(BASE64_ALPHABET[(value shr 6) and 0x3F])
        out.append("=")
    }
    return out.toString()
}

private const val HEADER_MAGIC = -0x3501DA80 // 0xcafe2580
private const val HEADER_SECOND_MAGIC = -0x6BEE6400 // 0x94119c00
private const val HEADER_FIXED_VALUE = 0x007c0000
private const val SAMPLE_RATE_ID_SHIFT = 27
private const val BODY_MAGIC = 0x40000000
private const val BAND_MARKER_BASE = 0x60030040
private const val FRAME_ESCAPE = 0xff
