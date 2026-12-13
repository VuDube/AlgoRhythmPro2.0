package com.algorhythm.pro

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.room.Room
import com.algorhythm.pro.data.AppDatabase
import com.algorhythm.pro.data.AppDatabaseMigrations

class AlgoApplication : Application() {
    lateinit var database: AppDatabase
        private set

    private val profilePrefs by lazy {
        getSharedPreferences("profile_prefs", Context.MODE_PRIVATE)
    }

    val activeProfileId: Int
        get() = profilePrefs.getInt(KEY_ACTIVE_PROFILE, 1)

    override fun onCreate() {
        super.onCreate()
        instance = this
        openProfileDatabase(activeProfileId)
    }

    fun switchDatabaseForProfile(profileId: Int) {
        if (profileId !in 1..5) return
        if (::database.isInitialized) {
            database.close()
        }
        profilePrefs.edit { putInt(KEY_ACTIVE_PROFILE, profileId) }
        openProfileDatabase(profileId)
    }

    fun databaseFileName(profileId: Int): String = "algo_rhythm_profile_$profileId.db"

    private fun openProfileDatabase(profileId: Int) {
        database = Room.databaseBuilder(
            this,
            AppDatabase::class.java,
            databaseFileName(profileId)
        )
            .addMigrations(*AppDatabaseMigrations.ALL)
            .build()
    }

    companion object {
        private const val KEY_ACTIVE_PROFILE = "active_profile_id"

        lateinit var instance: AlgoApplication
            private set
    }
}
