package com.algorhythm.pro.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.algorhythm.pro.model.SavedClipEmbedding
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipEmbeddingDao {

    @Query("SELECT * FROM saved_clip_embeddings")
    fun observeAll(): Flow<List<SavedClipEmbedding>>

    @Query("SELECT * FROM saved_clip_embeddings")
    suspend fun getAllOnce(): List<SavedClipEmbedding>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(embedding: SavedClipEmbedding)

    @Query("DELETE FROM saved_clip_embeddings WHERE trackId = :trackId")
    suspend fun deleteByTrackId(trackId: String)

    @Query("DELETE FROM saved_clip_embeddings")
    suspend fun clearAll()
}
