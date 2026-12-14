package com.algorhythm.pro.identification

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import com.algorhythm.pro.fingerprint.AudioFpJni
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder

class LibraryMatchEngine(
    private val repository: IdentificationRepository = IdentificationRepository()
) {

    suspend fun identifyFile(
        context: Context,
        uri: Uri,
        maxSeconds: Int = 30
    ): IdentificationResult = withContext(Dispatchers.IO) {
        val decoded = try {
            decodeToMono(context, uri, maxSeconds)
        } catch (e: Exception) {
            Log.w(TAG, "Could not decode audio: ${e.message}")
            return@withContext IdentificationResult.Failure(IdentificationResult.Reason.SERVICE_ERROR)
        }
        if (decoded == null || decoded.pcm.size < decoded.sampleRate) {
            return@withContext IdentificationResult.NoMatch
        }
        if (!AudioFpJni.isLibraryLoaded) {
            return@withContext IdentificationResult.Failure(IdentificationResult.Reason.SERVICE_ERROR)
        }
        val fingerprint = AudioFpJni.computeFingerprint(decoded.pcm, decoded.sampleRate)
        if (fingerprint.isNullOrBlank()) {
            return@withContext IdentificationResult.NoMatch
        }
        try {
            repository.identify(fingerprint, decoded.pcm.size / decoded.sampleRate)
        } catch (e: Exception) {
            Log.w(TAG, "Lookup failed: ${e.message}")
            IdentificationResult.Failure(IdentificationResult.Reason.NETWORK_ERROR)
        }
    }

    private data class DecodedAudio(val pcm: ShortArray, val sampleRate: Int)

    private fun decodeToMono(context: Context, uri: Uri, maxSeconds: Int): DecodedAudio? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                if (trackFormat.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    trackIndex = i
                    format = trackFormat
                    break
                }
            }
            if (trackIndex < 0 || format == null) {
                return null
            }
            val inputMime = format.getString(MediaFormat.KEY_MIME) ?: return null
            extractor.selectTrack(trackIndex)

            codec = MediaCodec.createDecoderByType(inputMime)
            codec.configure(format, null, null, 0)
            codec.start()

            val output = ArrayList<ShortArray>()
            var totalFrames = 0L
            var outputSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var outputChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val maxFrames = maxSeconds.toLong() * outputSampleRate
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false

            while (!sawOutputEos && totalFrames < maxFrames) {
                if (!sawInputEos) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex) ?: continue
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            sawInputEos = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outputIndex >= 0) {
                    val outputBuffer = codec.getOutputBuffer(outputIndex) ?: continue
                    val outputFormat = codec.outputFormat
                    outputSampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    outputChannels = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    val shortBuffer = outputBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val frames = shortBuffer.remaining() / outputChannels
                    if (frames > 0) {
                        val chunk = ShortArray(frames)
                        if (outputChannels == 1) {
                            shortBuffer.get(chunk, 0, frames)
                        } else {
                            var position = 0
                            for (frame in 0 until frames) {
                                var sum = 0
                                for (channel in 0 until outputChannels) {
                                    sum += shortBuffer.get()
                                }
                                chunk[position++] = (sum / outputChannels).toShort()
                            }
                        }
                        output.add(chunk)
                        totalFrames += frames
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        sawOutputEos = true
                    }
                } else if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (sawInputEos) {
                        sawOutputEos = true
                    }
                }
            }

            if (totalFrames <= 0) {
                return null
            }
            val pcm = ShortArray(totalFrames.toInt())
            var offset = 0
            for (chunk in output) {
                System.arraycopy(chunk, 0, pcm, offset, chunk.size)
                offset += chunk.size
            }
            return DecodedAudio(pcm, outputSampleRate)
        } finally {
            try {
                codec?.stop()
            } catch (e: Exception) {
                Log.w(TAG, "Codec stop failed: ${e.message}")
            }
            try {
                codec?.release()
            } catch (e: Exception) {
                Log.w(TAG, "Codec release failed: ${e.message}")
            }
            try {
                extractor.release()
            } catch (e: Exception) {
                Log.w(TAG, "Extractor release failed: ${e.message}")
            }
        }
    }

    companion object {
        private const val TAG = "AlgoRhythm_LibraryMatch"
    }
}
