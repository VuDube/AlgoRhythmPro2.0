package com.example

import android.app.Application
import androidx.room.Room
import com.example.data.AppDatabase

class AlgoApplication : Application() {
    lateinit var database: AppDatabase
        private set

    companion object {
        lateinit var instance: AlgoApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Load default primary profile database on creation
        switchDatabaseForProfile(1)
    }

    /**
     * Closes the active database instance, launching a completely local sandboxed
     * database matching the designated profile ID to isolate user discovery histories.
     */
    fun switchDatabaseForProfile(profileId: Int) {
        if (::database.isInitialized) {
            database.close()
        }
        database = Room.databaseBuilder(
            this,
            AppDatabase::class.java,
            "algo_rhythm_profile_$profileId.db"
        ).fallbackToDestructiveMigration()
         .build()
    }
}
