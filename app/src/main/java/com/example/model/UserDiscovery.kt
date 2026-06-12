package com.example.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_discoveries")
data class UserDiscovery(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val trackId: String,
    val title: String,
    val artist: String,
    val genre: String,
    val confidence: Float,
    val narrativeFlow: String,
    val timestamp: Long = System.currentTimeMillis()
)
