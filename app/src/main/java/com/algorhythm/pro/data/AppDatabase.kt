package com.algorhythm.pro.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.algorhythm.pro.model.QueuedTrack
import com.algorhythm.pro.model.SavedClipEmbedding
import com.algorhythm.pro.model.UserDiscovery

@Database(
    entities = [UserDiscovery::class, QueuedTrack::class, SavedClipEmbedding::class],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun discoveryDao(): DiscoveryDao
    abstract fun playbackDao(): PlaybackDao
    abstract fun clipEmbeddingDao(): ClipEmbeddingDao
}
