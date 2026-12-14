package com.algorhythm.pro.cactus

import com.algorhythm.pro.data.ClipEmbeddingDao
import com.algorhythm.pro.model.SavedClipEmbedding
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeClipDao : ClipEmbeddingDao {
    val items = mutableListOf<SavedClipEmbedding>()

    override fun observeAll(): Flow<List<SavedClipEmbedding>> = flowOf(items.toList())

    override suspend fun getAllOnce(): List<SavedClipEmbedding> = items.toList()

    override suspend fun insert(embedding: SavedClipEmbedding) {
        items.removeAll { it.trackId == embedding.trackId }
        items.add(embedding.copy(id = items.size + 1))
    }

    override suspend fun deleteByTrackId(trackId: String) {
        items.removeAll { it.trackId == trackId }
    }

    override suspend fun clearAll() {
        items.clear()
    }
}

class WhistleFallbackEngineTest {

    private fun clip(trackId: String, vector: FloatArray): SavedClipEmbedding =
        SavedClipEmbedding(
            trackId = trackId,
            title = "Title $trackId",
            artist = "Artist $trackId",
            embedding = WhistleFallbackEngine.encodePackedF16(vector),
            captureDate = 0L
        )

    @Test
    fun `below threshold yields no match`() {
        val best = clip("a", floatArrayOf(1f, 0f))
        val query = floatArrayOf(0.5f, 0.5f)
        val decision = WhistleFallbackEngine.decide(listOf(best to AudioVectors.cosine(query, floatArrayOf(1f, 0f)).toFloat()))
        assertNull(decision)
    }

    @Test
    fun `clear winner above threshold matches`() {
        val best = clip("a", floatArrayOf(1f, 0f))
        val decision = WhistleFallbackEngine.decide(
            listOf(best to 0.95f, clip("b", floatArrayOf(0f, 1f)) to 0.30f)
        )
        assertNotNull(decision)
        assertEquals("a", decision!!.trackId)
        assertEquals(0.95f, decision.score, 1e-6f)
    }

    @Test
    fun `ambiguous top two yields no match`() {
        val a = clip("a", floatArrayOf(1f, 0f))
        val b = clip("b", floatArrayOf(0f, 1f))
        val decision = WhistleFallbackEngine.decide(listOf(a to 0.90f, b to 0.88f))
        assertNull(decision)
    }

    @Test
    fun `single candidate above threshold matches`() {
        val decision = WhistleFallbackEngine.decide(listOf(clip("solo", floatArrayOf(1f)) to 0.85f))
        assertNotNull(decision)
        assertEquals("solo", decision!!.trackId)
    }

    @Test
    fun `f16 packing round trips`() {
        val values = floatArrayOf(0f, 1f, -1f, 0.5f, -0.25f, 123.5f, 1e-4f)
        val decoded = WhistleFallbackEngine.decodePackedF16(
            WhistleFallbackEngine.encodePackedF16(values),
            values.size
        )
        for (i in values.indices) {
            assertEquals(values[i], decoded[i], 1e-3f * maxOf(1f, kotlin.math.abs(values[i])))
        }
    }

    @Test
    fun `short clip is rejected before embedding`() {
        val dao = FakeClipDao()
        val engine = WhistleFallbackEngine(dao) {
            throw AssertionError("embedder must not run for short clips")
        }
        val short = ShortArray(16000 * 2)
        assertNull(runBlockingCompat { engine.match(short, 16000) })
    }

    @Test
    fun `match resolves the closest stored clip`() {
        val dao = FakeClipDao()
        kotlinx.coroutines.runBlocking {
            dao.insert(clip("alpha", floatArrayOf(1f, 0f, 0f)))
            dao.insert(clip("beta", floatArrayOf(0f, 1f, 0f)))
        }
        val engine = WhistleFallbackEngine(dao) { _ ->
            IntelligenceResult.Success(floatArrayOf(0.98f, 0.05f, 0f))
        }
        val pcm = ShortArray(16000 * 4)
        val match = kotlinx.coroutines.runBlocking { engine.match(pcm, 16000) }
        assertNotNull(match)
        assertEquals("alpha", match!!.trackId)
        assertTrue(match.score > 0.9f)
    }

    @Test
    fun `empty store yields no match`() {
        val dao = FakeClipDao()
        val engine = WhistleFallbackEngine(dao) { _ ->
            IntelligenceResult.Success(floatArrayOf(1f, 0f))
        }
        val match = kotlinx.coroutines.runBlocking { engine.match(ShortArray(16000 * 4), 16000) }
        assertNull(match)
    }

    private fun runBlockingCompat(block: suspend () -> Any?): Any? =
        kotlinx.coroutines.runBlocking { block() }
}
