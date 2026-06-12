package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.model.UserDiscovery
import kotlinx.coroutines.flow.Flow

@Dao
interface DiscoveryDao {
    @Query("SELECT * FROM user_discoveries ORDER BY timestamp DESC")
    fun getAllDiscoveries(): Flow<List<UserDiscovery>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiscovery(discovery: UserDiscovery)

    @Query("DELETE FROM user_discoveries WHERE id = :id")
    suspend fun deleteDiscoveryById(id: Int)
}
