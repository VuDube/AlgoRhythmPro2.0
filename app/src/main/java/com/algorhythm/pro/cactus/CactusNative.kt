package com.algorhythm.pro.cactus

internal object CactusNative {

    private val loadAttempt = runCatching { System.loadLibrary("cactuskit") }
    val libraryAvailable: Boolean get() = loadAttempt.isSuccess

    external fun nativeIsSupported(): Boolean

    external fun nativeLoadWeights(weights: ByteArray): Boolean

    external fun nativeModels(): Int

    external fun nativeInitAgent(systemPrompt: String, toolsJson: String): Boolean

    external fun nativeComplete(
        input: String?,
        pcm: FloatArray?,
        maxNewTokens: Int
    ): String?

    external fun nativeSetAudio(language: String, keywords: String, wordTimestamps: Boolean)

    external fun nativeTranscribe(
        pcm: FloatArray,
        language: String,
        keywords: String,
        wordTimestamps: Boolean
    ): String?

    external fun nativeDescribe(
        rgb: ByteArray,
        width: Int,
        height: Int,
        optionsJson: String,
        language: String,
        keywords: String
    ): String?

    external fun nativeEmbed(input: String?, pcm: FloatArray?): FloatArray?

    external fun nativeSetThreads(threads: Int)

    external fun nativeReset()

    external fun nativeLastError(): String?
}
