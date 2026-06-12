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
        database = Room.databaseBuilder(
            this,
            AppDatabase::class.java,
            "algo_rhythm_db"
        ).build()
    }
}
