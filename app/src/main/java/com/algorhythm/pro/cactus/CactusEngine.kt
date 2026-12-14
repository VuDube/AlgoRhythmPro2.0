package com.algorhythm.pro.cactus

import android.content.Context
import android.util.Log
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed class IntelligenceResult<out T> {
    data class Success<T>(val value: T) : IntelligenceResult<T>()
    data class Failure(val reason: FailureReason, val detail: String? = null) : IntelligenceResult<Nothing>()

    enum class FailureReason {
        NOT_SUPPORTED,
        WEIGHTS_MISSING,
        WEIGHTS_CORRUPT,
        CAPABILITY_UNAVAILABLE,
        ENGINE_ERROR,
        BUSY
    }
}

data class TranscriptResult(
    val text: String,
    val language: String,
    val words: List<TranscriptWord> = emptyList()
)

data class TranscriptWord(val word: String, val startMs: Long, val endMs: Long)

data class AgentAction(
    val name: String,
    val argumentsJson: String
)

data class AgentTurn(
    val actions: List<AgentAction>,
    val audioText: String? = null
)

class CactusEngine private constructor(
    private val context: Context,
    private val threads: Int
) {

    private val mutex = Mutex()
    private val loadedModel = AtomicReference<IntelligenceModel?>(null)

    val isSupported: Boolean
        get() = CactusNative.libraryAvailable && CactusNative.nativeIsSupported()

    suspend fun transcribe(
        pcm: FloatArray,
        language: String = "",
        keywords: List<String> = emptyList(),
        wordTimestamps: Boolean = false
    ): IntelligenceResult<TranscriptResult> = withContext(Dispatchers.Default) {
        mutex.withLock {
            ensureLoaded(IntelligenceModel.LISTENER)?.let { return@withContext it }
            CactusNative.nativeSetAudio(language, keywords.joinToString(","), wordTimestamps)
            val payload = CactusNative.nativeTranscribe(
                pcm,
                language,
                keywords.joinToString(","),
                wordTimestamps
            ) ?: return@withContext IntelligenceResult.Failure(
                IntelligenceResult.FailureReason.ENGINE_ERROR,
                CactusNative.nativeLastError()
            )
            val parsed = runCatching { parseTranscript(payload) }
            if (parsed.isSuccess) {
                IntelligenceResult.Success(parsed.getOrThrow())
            } else {
                IntelligenceResult.Failure(
                    IntelligenceResult.FailureReason.ENGINE_ERROR,
                    "Malformed transcript payload"
                )
            }
        }
    }

    suspend fun runAgentTurn(
        input: String? = null,
        pcm: FloatArray? = null,
        systemPrompt: String,
        toolsJson: String,
        maxNewTokens: Int = DEFAULT_MAX_NEW_TOKENS
    ): IntelligenceResult<AgentTurn> = withContext(Dispatchers.Default) {
        mutex.withLock {
            ensureLoaded(IntelligenceModel.ASSISTANT)?.let { return@withContext it }
            if (!CactusNative.nativeInitAgent(systemPrompt, toolsJson)) {
                return@withContext IntelligenceResult.Failure(
                    IntelligenceResult.FailureReason.ENGINE_ERROR,
                    CactusNative.nativeLastError()
                )
            }
            val payload = CactusNative.nativeComplete(input, pcm, maxNewTokens)
                ?: return@withContext IntelligenceResult.Failure(
                    IntelligenceResult.FailureReason.ENGINE_ERROR,
                    CactusNative.nativeLastError()
                )
            val parsed = runCatching { parseAgentTurn(payload) }
            if (parsed.isSuccess) {
                IntelligenceResult.Success(parsed.getOrThrow())
            } else {
                IntelligenceResult.Failure(
                    IntelligenceResult.FailureReason.ENGINE_ERROR,
                    "Malformed agent payload"
                )
            }
        }
    }

    suspend fun embedAudio(pcm: FloatArray): IntelligenceResult<FloatArray> =
        embed { CactusNative.nativeEmbed(null, pcm) }

    suspend fun embedText(input: String): IntelligenceResult<FloatArray> =
        embed { CactusNative.nativeEmbed(input, null) }

    suspend fun describeImage(
        rgb: ByteArray,
        width: Int,
        height: Int,
        optionsJson: String = "{}",
        language: String = "",
        keywords: List<String> = emptyList()
    ): IntelligenceResult<String> = withContext(Dispatchers.Default) {
        mutex.withLock {
            ensureLoaded(IntelligenceModel.VISION)?.let { return@withContext it }
            val payload = CactusNative.nativeDescribe(
                rgb,
                width,
                height,
                optionsJson,
                language,
                keywords.joinToString(",")
            ) ?: return@withContext IntelligenceResult.Failure(
                IntelligenceResult.FailureReason.ENGINE_ERROR,
                CactusNative.nativeLastError()
            )
            IntelligenceResult.Success(payload)
        }
    }

    private suspend fun embed(
        call: () -> FloatArray?
    ): IntelligenceResult<FloatArray> = withContext(Dispatchers.Default) {
        mutex.withLock {
            val vector = call()
                ?: return@withContext IntelligenceResult.Failure(
                    IntelligenceResult.FailureReason.ENGINE_ERROR,
                    CactusNative.nativeLastError()
                )
            if (vector.isEmpty()) {
                return@withContext IntelligenceResult.Failure(
                    IntelligenceResult.FailureReason.ENGINE_ERROR,
                    "Empty embedding"
                )
            }
            IntelligenceResult.Success(vector)
        }
    }

    private fun ensureLoaded(
        model: IntelligenceModel
    ): IntelligenceResult.Failure? {
        if (!isSupported) {
            return IntelligenceResult.Failure(IntelligenceResult.FailureReason.NOT_SUPPORTED)
        }
        if (loadedModel.get() == model) {
            return null
        }
        val bytes = readAsset(model.assetPath)
        if (bytes == null) {
            return IntelligenceResult.Failure(IntelligenceResult.FailureReason.WEIGHTS_MISSING)
        }
        if (!verifySha256(bytes, model.sha256)) {
            return IntelligenceResult.Failure(IntelligenceResult.FailureReason.WEIGHTS_CORRUPT)
        }
        CactusNative.nativeReset()
        CactusNative.nativeSetThreads(threads)
        if (!CactusNative.nativeLoadWeights(bytes)) {
            return IntelligenceResult.Failure(
                IntelligenceResult.FailureReason.WEIGHTS_CORRUPT,
                CactusNative.nativeLastError()
            )
        }
        loadedModel.set(model)
        Log.i(TAG, "Intelligence bundle ready (${bytes.size} bytes)")
        return null
    }

    private fun readAsset(path: String): ByteArray? = try {
        context.assets.open(path).use { stream ->
            val bytes = ByteArray(stream.available())
            var offset = 0
            while (offset < bytes.size) {
                val read = stream.read(bytes, offset, bytes.size - offset)
                if (read <= 0) break
                offset += read
            }
            if (offset == bytes.size) bytes else null
        }
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val TAG = "AlgoRhythm_Intel"
        const val DEFAULT_MAX_NEW_TOKENS = 256

        @Volatile
        private var instance: CactusEngine? = null

        fun getInstance(context: Context): CactusEngine =
            instance ?: synchronized(this) {
                instance ?: CactusEngine(
                    context.applicationContext,
                    threads = defaultThreads()
                ).also { instance = it }
            }

        private fun defaultThreads(): Int =
            (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 6)

        fun verifySha256(bytes: ByteArray, expectedHex: String): Boolean {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val actual = digest.joinToString("") { "%02x".format(it) }
            return actual.equals(expectedHex, ignoreCase = true)
        }

        fun parseTranscript(payload: String): TranscriptResult {
            val json = org.json.JSONObject(payload)
            val words = mutableListOf<TranscriptWord>()
            if (json.has("words")) {
                val wordsArray = json.getJSONArray("words")
                for (i in 0 until wordsArray.length()) {
                    val word = wordsArray.getJSONObject(i)
                    words.add(
                        TranscriptWord(
                            word = word.optString("word"),
                            startMs = (word.optDouble("start", 0.0) * 1000).toLong(),
                            endMs = (word.optDouble("end", 0.0) * 1000).toLong()
                        )
                    )
                }
            }
            return TranscriptResult(
                text = json.optString("text"),
                language = json.optString("language"),
                words = words
            )
        }

        fun parseAgentTurn(payload: String): AgentTurn {
            val json = org.json.JSONObject(payload)
            val actions = mutableListOf<AgentAction>()
            val calls = json.optJSONArray("function_calls") ?: json.optJSONArray("calls")
            calls?.let { array ->
                for (i in 0 until array.length()) {
                    val call = array.getJSONObject(i)
                    val name = call.optString("name").ifBlank { call.optString("function") }
                    if (name.isBlank()) continue
                    val arguments = when {
                        call.has("arguments") && call.opt("arguments") is org.json.JSONObject ->
                            call.getJSONObject("arguments").toString()
                        call.has("arguments") -> call.opt("arguments").toString()
                        else -> "{}"
                    }
                    actions.add(AgentAction(name, arguments))
                }
            }
            return AgentTurn(
                actions = actions,
                audioText = json.optString("audio_text").takeIf { it.isNotBlank() }
            )
        }
    }
}
