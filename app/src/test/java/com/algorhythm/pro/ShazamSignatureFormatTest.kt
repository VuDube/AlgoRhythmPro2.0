package com.algorhythm.pro

import com.algorhythm.pro.fingerprint.Fingerprint
import com.algorhythm.pro.fingerprint.FrequencyBand
import com.algorhythm.pro.fingerprint.FrequencyPeak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.CRC32

class ShazamSignatureFormatTest {

    private fun fingerprintOf(
        bands: List<Pair<FrequencyBand, List<FrequencyPeak>>>,
        sampleCount: Int = 128000,
        sampleRateHz: Int = 16000
    ): Fingerprint = Fingerprint(
        sampleRateHz = sampleRateHz,
        sampleCount = sampleCount,
        peaksByBand = bands.toMap()
    )

    private fun readU32(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    @Test
    fun `header carries magic values, sample rate id and fixed value`() {
        val encoded = fingerprintOf(emptyList()).encode()

        assertEquals(0xcafe2580.toInt(), readU32(encoded, 0))
        assertEquals(0x94119c00.toInt(), readU32(encoded, 12))
        assertEquals(3 shl 27, readU32(encoded, 28))
        assertEquals(0x007c0000, readU32(encoded, 44))
        assertEquals(0x40000000, readU32(encoded, 48))
    }

    @Test
    fun `sample count is padded by 240 ms of samples`() {
        val encoded = fingerprintOf(emptyList(), sampleCount = 128000).encode()

        assertEquals(128000 + 3840, readU32(encoded, 40))
    }

    @Test
    fun `every supported sample rate has its own id and padding`() {
        for ((rate, expected) in listOf(
            8000 to (1 to 1920),
            11025 to (2 to 2646),
            16000 to (3 to 3840),
            32000 to (4 to 7680),
            44100 to (5 to 10584),
            48000 to (6 to 11520)
        )) {
            val encoded = Fingerprint(rate, 0, emptyMap()).encode()
            assertEquals("rate $rate", expected.first shl 27, readU32(encoded, 28))
            assertEquals("rate $rate", expected.second, readU32(encoded, 40))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `unsupported sample rate is refused`() {
        Fingerprint(22050, 0, emptyMap()).encode()
    }

    @Test
    fun `duration keeps the released f32 truncation`() {
        assertEquals(250, Fingerprint(16000, 4016, emptyMap()).durationMs())
        assertEquals(1531, Fingerprint(16000, 24500, emptyMap()).durationMs())
    }

    @Test
    fun `both length fields hold everything after the header`() {
        val encoded = fingerprintOf(
            listOf(FrequencyBand.Hz250To520 to listOf(FrequencyPeak(0, 0x1234, 0x5678)))
        ).encode()

        val bodyLength = encoded.size - 48
        assertEquals(bodyLength, readU32(encoded, 8))
        assertEquals(bodyLength, readU32(encoded, 52))
    }

    @Test
    fun `checksum covers every byte after itself`() {
        val encoded = fingerprintOf(
            listOf(FrequencyBand.Hz1450To3500 to listOf(FrequencyPeak(3, 7, 9)))
        ).encode()

        val crc = CRC32()
        crc.update(encoded, 8, encoded.size - 8)
        assertEquals(crc.value.toInt(), readU32(encoded, 4))
    }

    @Test
    fun `peaks are written as frame deltas with magnitude and refined bin`() {
        val encoded = fingerprintOf(
            listOf(
                FrequencyBand.Hz250To520 to listOf(
                    FrequencyPeak(0, 0x1234, 0x5678),
                    FrequencyPeak(7, 0x4321, 0x8765)
                )
            )
        ).encode()

        val expected = byteArrayOf(
            0, 0x34, 0x12, 0x78, 0x56,
            7, 0x21, 0x43, 0x65, (0x87).toByte()
        )
        for ((i, b) in expected.withIndex()) {
            assertEquals("delta byte $i", b.toInt(), encoded[64 + i].toInt())
        }
    }

    @Test
    fun `a gap of 255 frames or more escapes with an absolute frame index`() {
        for (frame in listOf(255, 300)) {
            val encoded = fingerprintOf(
                listOf(
                    FrequencyBand.Hz250To520 to listOf(
                        FrequencyPeak(0, 1, 2),
                        FrequencyPeak(frame, 3, 4)
                    )
                )
            ).encode()

            assertEquals(0xff, encoded[69].toInt() and 0xFF)
            assertEquals(frame, readU32(encoded, 70))
            assertEquals(0, encoded[74].toInt())
        }
    }

    @Test
    fun `a band is padded to a multiple of four bytes`() {
        val encoded = fingerprintOf(
            listOf(FrequencyBand.Hz250To520 to listOf(FrequencyPeak(0, 1, 2)))
        ).encode()

        assertEquals(5, readU32(encoded, 60))
        assertEquals(56 + 8 + 5 + 3, encoded.size)
        assertEquals(0, encoded[encoded.size - 1].toInt())
        assertEquals(0, encoded[encoded.size - 2].toInt())
        assertEquals(0, encoded[encoded.size - 3].toInt())
    }

    @Test
    fun `bands are written in ascending order`() {
        val encoded = fingerprintOf(
            listOf(
                FrequencyBand.Hz3500To5500 to listOf(FrequencyPeak(0, 1, 2)),
                FrequencyBand.Hz520To1450 to listOf(FrequencyPeak(0, 1, 2)),
                FrequencyBand.Hz1450To3500 to listOf(FrequencyPeak(0, 1, 2)),
                FrequencyBand.Hz250To520 to listOf(FrequencyPeak(0, 1, 2))
            )
        ).encode()

        val markers = mutableListOf<Int>()
        var offset = 56
        while (offset < encoded.size) {
            markers.add(readU32(encoded, offset))
            val peaksLength = readU32(encoded, offset + 4)
            offset += 8 + peaksLength + (4 - peaksLength % 4) % 4
        }
        assertEquals(
            listOf(0x60030040, 0x60030041, 0x60030042, 0x60030043),
            markers
        )
    }

    @Test
    fun `a frequency falls in the band whose bounds hold it`() {
        assertEquals(FrequencyBand.Hz250To520, FrequencyBand.containing(250))
        assertEquals(FrequencyBand.Hz250To520, FrequencyBand.containing(519))
        assertEquals(FrequencyBand.Hz520To1450, FrequencyBand.containing(520))
        assertEquals(FrequencyBand.Hz1450To3500, FrequencyBand.containing(1450))
        assertEquals(FrequencyBand.Hz3500To5500, FrequencyBand.containing(3500))
        assertEquals(FrequencyBand.Hz3500To5500, FrequencyBand.containing(5500))
        assertEquals(null, FrequencyBand.containing(249))
        assertEquals(null, FrequencyBand.containing(5501))
    }

    @Test
    fun `data uri is prefix plus standard base64 of the payload`() {
        val uri = fingerprintOf(
            listOf(FrequencyBand.Hz520To1450 to listOf(FrequencyPeak(11, 22, 33)))
        ).toDataUri()

        assertTrue(uri.startsWith("data:audio/vnd.shazam.sig;base64,"))
        val payload = Base64.getDecoder().decode(uri.substringAfter("base64,"))

        val out = ByteArrayOutputStream()
        out.write(fingerprintOf(
            listOf(FrequencyBand.Hz520To1450 to listOf(FrequencyPeak(11, 22, 33)))
        ).encode())
        assertTrue(payload.contentEquals(out.toByteArray()))
    }
}
