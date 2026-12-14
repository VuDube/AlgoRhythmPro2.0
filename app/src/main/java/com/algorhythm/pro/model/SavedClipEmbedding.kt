package com.algorhythm.pro.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "saved_clip_embeddings", indices = [Index(value = ["trackId"], unique = true)])
data class SavedClipEmbedding(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val trackId: String,
    val title: String,
    val artist: String,
    val embedding: ByteArray,
    val captureDate: Long
) {
    override fun equals(other: Any?): Boolean =
        other is SavedClipEmbedding && other.id == id && other.trackId == trackId

    override fun hashCode(): Int = trackId.hashCode() * 31 + id
}
