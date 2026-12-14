package com.algorhythm.pro.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playback_queue")
data class QueuedTrack(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val position: Int,
    val mediaId: String,
    val title: String,
    val artist: String,
    val sourceUri: String,
    val artworkUrl: String? = null
)
