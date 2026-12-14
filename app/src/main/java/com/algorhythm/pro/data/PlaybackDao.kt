package com.algorhythm.pro.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.algorhythm.pro.model.QueuedTrack
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackDao {

    @Query("SELECT * FROM playback_queue ORDER BY position ASC")
    fun observeQueue(): Flow<List<QueuedTrack>>

    @Query("SELECT * FROM playback_queue ORDER BY position ASC")
    suspend fun getQueue(): List<QueuedTrack>

    @Query("DELETE FROM playback_queue")
    suspend fun clearQueue()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tracks: List<QueuedTrack>)

    @Query("SELECT COUNT(*) FROM playback_queue")
    suspend fun count(): Int
}
