package com.algorhythm.pro.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.algorhythm.pro.model.UserDiscovery

@Database(entities = [UserDiscovery::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun discoveryDao(): DiscoveryDao
}
