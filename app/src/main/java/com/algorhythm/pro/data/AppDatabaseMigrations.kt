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

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `playback_queue` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`position` INTEGER NOT NULL, " +
                    "`mediaId` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`artist` TEXT NOT NULL, " +
                    "`sourceUri` TEXT NOT NULL, " +
                    "`artworkUrl` TEXT)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `saved_clip_embeddings` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`trackId` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`artist` TEXT NOT NULL, " +
                    "`embedding` BLOB NOT NULL, " +
                    "`captureDate` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_saved_clip_embeddings_trackId` " +
                    "ON `saved_clip_embeddings` (`trackId`)"
            )
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE user_discoveries ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}
