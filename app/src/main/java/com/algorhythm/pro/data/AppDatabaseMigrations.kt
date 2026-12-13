package com.algorhythm.pro.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object AppDatabaseMigrations {

    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE user_discoveries ADD COLUMN album TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE user_discoveries ADD COLUMN streamUrl TEXT")
            db.execSQL("ALTER TABLE user_discoveries ADD COLUMN artworkUrl TEXT")
            db.execSQL("ALTER TABLE user_discoveries ADD COLUMN mbid TEXT")
            db.execSQL("ALTER TABLE user_discoveries ADD COLUMN acoustid TEXT")
            db.execSQL("ALTER TABLE user_discoveries ADD COLUMN identifiedAt INTEGER NOT NULL DEFAULT 0")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
