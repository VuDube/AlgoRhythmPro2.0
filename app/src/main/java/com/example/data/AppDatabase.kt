package com.example.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.model.UserDiscovery

@Database(entities = [UserDiscovery::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun discoveryDao(): DiscoveryDao
}
