package com.algorhythm.pro.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_discoveries")
data class UserDiscovery(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val genre: String = "",
    val confidence: Float = 0f,
    val narrativeFlow: String = "",
    val streamUrl: String? = null,
    val artworkUrl: String? = null,
    val mbid: String? = null,
    val acoustid: String? = null,
    val identifiedAt: Long = 0L,
    val favorite: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)
