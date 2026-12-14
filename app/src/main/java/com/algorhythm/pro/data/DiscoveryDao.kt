package com.algorhythm.pro.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.algorhythm.pro.model.UserDiscovery
import kotlinx.coroutines.flow.Flow

@Dao
interface DiscoveryDao {
    @Query("SELECT * FROM user_discoveries ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<UserDiscovery>>

    @Query("SELECT * FROM user_discoveries ORDER BY timestamp DESC LIMIT 1")
    fun observeLatest(): Flow<UserDiscovery?>

    @Query(
        "SELECT * FROM user_discoveries WHERE title LIKE '%' || :query || '%' " +
            "OR artist LIKE '%' || :query || '%' OR genre LIKE '%' || :query || '%' " +
            "ORDER BY timestamp DESC"
    )
    fun search(query: String): Flow<List<UserDiscovery>>

    @Query("SELECT * FROM user_discoveries ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<UserDiscovery>

    @Query("SELECT * FROM user_discoveries WHERE favorite = 1 ORDER BY timestamp DESC")
    fun observeFavorites(): Flow<List<UserDiscovery>>

    @Query("UPDATE user_discoveries SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Int, favorite: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiscovery(discovery: UserDiscovery): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(discoveries: List<UserDiscovery>)

    @Query("DELETE FROM user_discoveries WHERE id = :id")
    suspend fun deleteDiscoveryById(id: Int)

    @Query("DELETE FROM user_discoveries")
    suspend fun clearAll()
}
