package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ContentItemEntity::class,
        FeedSourceEntity::class,
        PlaylistEntity::class,
        PlaylistItemCrossRef::class,
        DownloadTaskEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun contentDao(): ContentDao
    abstract fun feedSourceDao(): FeedSourceDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE content_items ADD COLUMN resolverKey TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN streamResolvedAtEpochMs INTEGER")
                db.execSQL("ALTER TABLE content_items ADD COLUMN streamExpiresAtEpochMs INTEGER")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE download_tasks ADD COLUMN downloadKind TEXT NOT NULL DEFAULT 'progressive_http'",
                )
                db.execSQL(
                    "ALTER TABLE download_tasks ADD COLUMN progressPercent REAL",
                )
            }
        }
    }
}

